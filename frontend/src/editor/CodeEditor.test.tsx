import { cleanup, render } from '@testing-library/react';
import { StrictMode } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { CodeEditor } from './CodeEditor';
import { DECIDE_TYPES } from './decideTypes';

interface FakeEditor {
  readonly options: Record<string, unknown>;
  readonly host: HTMLElement;
  value: string;
  change: () => void;
  readonly disposeListener: () => void;
  readonly dispose: () => void;
  readonly disposeModel: () => void;
}

const editors = vi.hoisted((): FakeEditor[] => []);
// Set once at import, so the calls are kept outside the mocks that each test clears.
const diagnostics = vi.hoisted((): unknown[] => []);
const compilerOptions = vi.hoisted((): unknown[] => []);
const typeLibraries = vi.hoisted((): string[] => []);

vi.mock('monaco-editor/editor', () => ({
  editor: {
    create(host: HTMLElement, options: Record<string, unknown>) {
      const fake: FakeEditor = {
        options,
        host,
        value: String(options.value),
        change: () => undefined,
        disposeListener: vi.fn(),
        dispose: vi.fn(),
        disposeModel: vi.fn(),
      };
      editors.push(fake);
      return {
        getValue: () => fake.value,
        getModel: () => ({ dispose: fake.disposeModel }),
        onDidChangeModelContent(listener: () => void) {
          fake.change = listener;
          return { dispose: fake.disposeListener };
        },
        dispose: fake.dispose,
      };
    },
  },
}));
vi.mock('monaco-editor/features/bracketMatching/register', () => ({}));
vi.mock('monaco-editor/features/find/register', () => ({}));
vi.mock('monaco-editor/features/hover/register', () => ({}));
vi.mock('monaco-editor/languages/definitions/javascript/register', () => ({}));
vi.mock('monaco-editor/languages/features/typescript/register', () => ({
  javascriptDefaults: {
    setDiagnosticsOptions: (options: unknown) => diagnostics.push(options),
    getCompilerOptions: () => ({ allowJs: true }),
    setCompilerOptions: (options: unknown) => compilerOptions.push(options),
    addExtraLib: (content: string) => typeLibraries.push(content),
  },
}));

beforeEach(() => {
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  editors.length = 0;
});

const live = () =>
  editors.filter((editor) => vi.mocked(editor.dispose).mock.calls.length === 0);

test('creates a JavaScript editor named for the code, which Tab leaves', () => {
  const view = render(<CodeEditor initialCode="start" onChange={vi.fn()} />);

  expect(editors).toHaveLength(1);
  expect(editors[0]?.options).toMatchObject({
    value: 'start',
    language: 'javascript',
    ariaLabel: 'Strategy code',
    tabFocusMode: true,
  });
  expect(view.container.contains(editors[0]?.host ?? null)).toBe(true);
});

test('asks for syntax and early errors without suggestions', () => {
  expect(diagnostics).toEqual([
    {
      noSemanticValidation: false,
      noSyntaxValidation: false,
      noSuggestionDiagnostics: true,
    },
  ]);
});

test('knows the types of decide() and keeps null in them', () => {
  expect(typeLibraries).toEqual([DECIDE_TYPES]);
  expect(compilerOptions).toEqual([{ allowJs: true, strictNullChecks: true }]);
});

test('reports a change to the latest listener without a new editor', () => {
  const first = vi.fn();
  const latest = vi.fn();
  const view = render(<CodeEditor initialCode="start" onChange={first} />);
  view.rerender(<CodeEditor initialCode="other" onChange={latest} />);
  const [editor] = editors;
  if (!editor) throw new Error('no editor was created');

  editor.value = 'changed';
  editor.change();

  expect(latest).toHaveBeenCalledWith('changed');
  expect(first).not.toHaveBeenCalled();
  expect(editors).toHaveLength(1);
});

test('disposes the editor, its listener and its model on unmount', () => {
  const view = render(<CodeEditor initialCode="" onChange={vi.fn()} />);

  view.unmount();

  expect(editors[0]?.disposeListener).toHaveBeenCalledOnce();
  expect(editors[0]?.dispose).toHaveBeenCalledOnce();
  expect(editors[0]?.disposeModel).toHaveBeenCalledOnce();
});

test('keeps exactly one live editor under strict mode', () => {
  render(
    <StrictMode>
      <CodeEditor initialCode="" onChange={vi.fn()} />
    </StrictMode>,
  );

  expect(editors.length).toBeGreaterThan(1);
  expect(live()).toHaveLength(1);
});
