import * as monaco from 'monaco-editor/editor';
import 'monaco-editor/features/bracketMatching/register';
import 'monaco-editor/features/find/register';
import 'monaco-editor/features/hover/register';
import 'monaco-editor/languages/definitions/javascript/register';
import { javascriptDefaults } from 'monaco-editor/languages/features/typescript/register';
import { useEffect, useEffectEvent, useRef, useState } from 'react';
import { DECIDE_TYPES } from './decideTypes';

// checkJs stays off, so plain JavaScript gets syntax and early errors only.
javascriptDefaults.setDiagnosticsOptions({
  noSemanticValidation: false,
  noSyntaxValidation: false,
  noSuggestionDiagnostics: true,
});
// Without strict null checks a hover leaves out "| null".
javascriptDefaults.setCompilerOptions({
  ...javascriptDefaults.getCompilerOptions(),
  strictNullChecks: true,
});
javascriptDefaults.addExtraLib(DECIDE_TYPES, 'ts:decide.d.ts');

interface CodeEditorProps {
  /** Read once: the editor owns the text afterwards. */
  readonly initialCode: string;
  readonly onChange: (code: string) => void;
}

export function CodeEditor({ initialCode, onChange }: CodeEditorProps) {
  const host = useRef<HTMLDivElement>(null);
  const [startCode] = useState(initialCode);
  const reportChange = useEffectEvent(onChange);

  useEffect(() => {
    if (!host.current) return;
    const editor = monaco.editor.create(host.current, {
      value: startCode,
      language: 'javascript',
      theme: 'vs-dark',
      ariaLabel: 'Strategy code',
      // Tab leaves the editor, so a keyboard user reaches the buttons.
      tabFocusMode: true,
      automaticLayout: true,
      minimap: { enabled: false },
    });
    const listener = editor.onDidChangeModelContent(() => {
      reportChange(editor.getValue());
    });

    return () => {
      const model = editor.getModel();
      listener.dispose();
      editor.dispose();
      model?.dispose();
    };
  }, [startCode]);

  return <div ref={host} className="code-editor" />;
}
