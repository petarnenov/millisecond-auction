// @vitest-environment node
import { expect, test, vi } from 'vitest';
import { DECIDE_TYPES } from './decideTypes';
import { STARTER_STRATEGY } from './starterStrategy';

interface TextPart {
  readonly text: string;
}

interface Hover {
  readonly displayParts: readonly TextPart[];
  readonly documentation: readonly TextPart[];
}

interface Worker {
  getQuickInfoAtPosition(file: string, offset: number): Promise<Hover>;
  getSyntacticDiagnostics(file: string): Promise<unknown[]>;
  getSemanticDiagnostics(file: string): Promise<unknown[]>;
}

/** The part of Monaco's TypeScript worker in use here; the package has no declarations for it. */
interface WorkerModule {
  readonly TypeScriptWorker: new (context: object, data: object) => Worker;
}

const { TypeScriptWorker } = await vi.importActual<WorkerModule>(
  'monaco-editor/languages/features/typescript/tsWorker',
);

const FILE = 'inmemory://model/1';
const JOB =
  '{ id: number; remaining: number; deadline: number; reward: number; }';

const worker = new TypeScriptWorker(
  {
    getMirrorModels: () => [
      {
        uri: { path: '/1', toString: () => FILE },
        version: 1,
        getValue: () => STARTER_STRATEGY,
      },
    ],
  },
  {
    compilerOptions: {
      allowNonTsExtensions: true,
      allowJs: true,
      target: 99,
      strictNullChecks: true,
    },
    extraLibs: { 'ts:decide.d.ts': { content: DECIDE_TYPES, version: 1 } },
  },
);

const joined = (parts: readonly TextPart[]) =>
  parts
    .map(({ text }) => text)
    .join('')
    .replace(/\s+/g, ' ');

/** Hovers the first character of `word` in the first place where `context` stands. */
async function hover(context: string, word: string) {
  const start = STARTER_STRATEGY.indexOf(context);
  if (start < 0) throw new Error(`the starter has no "${context}"`);
  const offset = start + context.indexOf(word);
  const info = await worker.getQuickInfoAtPosition(FILE, offset);
  return { type: joined(info.displayParts), text: joined(info.documentation) };
}

test.each([
  ['round', 'number'],
  ['credits', 'number'],
  ['cores', 'number'],
  ['jobs', `${JOB}[]`],
  ['lastClearingPrice', 'number | null'],
  ['memory', 'JsonValue'],
])('shows the type and a description of %s', async (name, type) => {
  const shown = await hover(
    '{ round, credits, cores, jobs, lastClearingPrice, memory }',
    name,
  );

  expect(shown.type).toBe(`(parameter) ${name}: ${type}`);
  expect(shown.text).not.toBe('');
});

test.each([
  ['job.deadline', 'deadline', '(property) deadline: number'],
  ['job.remaining', 'remaining', '(property) remaining: number'],
  ['urgent.reward', 'reward', '(property) reward: number'],
  ['urgent.id', 'id', '(property) id: number'],
  ['jobId: urgent', 'jobId', '(property) jobId: number'],
  ['price }]', 'price', '(property) price: number'],
  [
    'bids: [{',
    'bids',
    '(property) Decision.bids: { jobId: number; price: number; }[]',
  ],
  ['memory };', 'memory', '(property) Decision.memory?: JsonValue | undefined'],
])('shows the type and a description at %s', async (context, word, type) => {
  const shown = await hover(context, word);

  expect(shown.type).toBe(type);
  expect(shown.text).not.toBe('');
});

test('shows the shape of a job at a job', async () => {
  const shown = await hover('job =>', 'job');

  expect(shown.type).toBe(`(parameter) job: ${JOB}`);
});

test('underlines nothing in the starter strategy', async () => {
  expect(await worker.getSyntacticDiagnostics(FILE)).toEqual([]);
  expect(await worker.getSemanticDiagnostics(FILE)).toEqual([]);
});
