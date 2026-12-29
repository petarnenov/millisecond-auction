import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { act, StrictMode } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { SAMPLE_STRATEGY } from './sampleStrategy';
import { STARTER_STRATEGY } from './starterStrategy';
import { StrategyEditor } from './StrategyEditor';

vi.mock('monaco-editor/editor', () => ({
  editor: {
    create(host: HTMLElement, options: { value: string; ariaLabel: string }) {
      const area = document.createElement('textarea');
      area.setAttribute('aria-label', options.ariaLabel);
      area.value = options.value;
      host.append(area);
      return {
        getValue: () => area.value,
        getModel: () => null,
        onDidChangeModelContent(listener: () => void) {
          area.addEventListener('input', listener);
          return {
            dispose: () => {
              area.removeEventListener('input', listener);
            },
          };
        },
        dispose: () => {
          area.remove();
        },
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
    setDiagnosticsOptions: () => undefined,
    getCompilerOptions: () => ({}),
    setCompilerOptions: () => undefined,
    addExtraLib: () => undefined,
  },
}));

const VALID = 'The strategy is valid. It played 50 rounds without a problem.';
const NOT_SAVED = 'Save the strategy with this name and code to start a match.';
const GONE = 'A chosen strategy no longer exists. Save the strategy again.';
const RAW = 'org.postgresql.util.PSQLException: refused at db-internal:5432';

type Operation = 'bots' | 'validate' | 'save' | 'start' | 'enter';
type Answer = () => Response | Promise<Response>;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

const working = (): Record<Operation, Answer> => ({
  bots: () => json([{ origin: 'HOUSE', versionId: 'a', name: 'Alpha' }]),
  validate: () => json({ valid: true, rounds: 50 }),
  save: () => json({ versionId: 'mine', versionNumber: 2 }, 201),
  start: () => json({ matchId: 'm' }, 201),
  enter: () => json({ tournamentId: 't1' }, 201),
});

const server = working();
const requests: { operation: Operation; body: string }[] = [];
const onStarted = vi.fn();
const onEntered = vi.fn();

function operationOf(url: string, method: string): Operation {
  if (url === '/api/matches') return 'start';
  if (url === '/api/tournaments') return 'enter';
  if (url === '/api/strategies/validate') return 'validate';
  return method === 'POST' ? 'save' : 'bots';
}

beforeEach(() => {
  Object.assign(server, working());
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const operation = operationOf(url, init.method ?? 'GET');
    const body = typeof init.body === 'string' ? init.body : '';
    requests.push({ operation, body });
    return server[operation]();
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  window.sessionStorage.clear();
  requests.length = 0;
  onStarted.mockReset();
  onEntered.mockReset();
});

function deferred() {
  let resolve: (response: Response) => void = () => undefined;
  const promise = new Promise<Response>((settle) => {
    resolve = settle;
  });
  return { promise, resolve };
}

const practice = () =>
  within(screen.getByRole('form', { name: 'Practice match' }));
const tournament = () =>
  within(screen.getByRole('form', { name: 'Tournament' }));
const botsShown = () =>
  waitFor(() => practice().getByRole('checkbox', { name: /Alpha/ }));

async function show() {
  const view = render(
    <StrictMode>
      <StrategyEditor onStarted={onStarted} onEntered={onEntered} />
    </StrictMode>,
  );
  await botsShown();
  return view;
}

const textbox = (name: string) =>
  screen.getByRole<HTMLInputElement>('textbox', { name });
const writeCode = (code: string) => {
  fireEvent.input(textbox('Strategy code'), { target: { value: code } });
};
const writeName = (name: string) => {
  fireEvent.change(textbox('Name'), { target: { value: name } });
};
const button = (name: string) =>
  screen.getByRole<HTMLButtonElement>('button', { name });
const startButton = () => button('Start practice match');
const statusOf = (role: 'region' | 'form', name: string) =>
  within(screen.getByRole(role, { name })).getAllByRole('status').at(-1)
    ?.textContent;
const validation = () => statusOf('region', 'Validation');
const saving = () => statusOf('form', 'Save');
const starting = () => statusOf('form', 'Practice match');
const savesAs = (versionId: string, versionNumber: number) => {
  server.save = () => json({ versionId, versionNumber }, 201);
};
const sent = (operation: Operation) =>
  requests.filter((request) => request.operation === operation);

async function save(name = 'Mine') {
  writeName(name);
  fireEvent.click(button('Save'));
  await waitFor(() => {
    expect(saving()).toBe('Saved as version 2.');
  });
}

async function answered(name: string) {
  await waitFor(() => {
    expect(button(name).disabled).toBe(false);
  });
}

test('starts from the starter strategy, without a name and without a saved version', async () => {
  await show();

  expect(textbox('Strategy code').value).toBe(STARTER_STRATEGY);
  expect(textbox('Name').value).toBe('');
  expect(startButton().disabled).toBe(true);
  expect(screen.getByText(NOT_SAVED)).toBeDefined();
});

test('validates the shown code and drops the result when the code changes', async () => {
  await show();
  writeCode('first');
  fireEvent.click(button('Validate'));
  await waitFor(() => {
    expect(validation()).toBe(VALID);
  });
  expect(sent('validate')).toEqual([
    { operation: 'validate', body: '{"code":"first"}' },
  ]);

  writeCode('second');

  expect(validation()).toBe('');
});

test('does not show the answer for older code and waits for it before the next one', async () => {
  const answer = deferred();
  server.validate = () => answer.promise;
  await show();
  fireEvent.click(button('Validate'));

  writeCode('newer');
  expect(button('Validate').disabled).toBe(true);
  answer.resolve(json({ valid: true, rounds: 50 }));
  await answered('Validate');

  expect(validation()).toBe('');
});

test('sends one validation on a double click', async () => {
  const answer = deferred();
  server.validate = () => answer.promise;
  await show();

  act(() => {
    fireEvent.click(button('Validate'));
    // Not yet drawn as disabled, so only the request guard stops the second.
    expect(button('Validate').disabled).toBe(false);
    fireEvent.click(button('Validate'));
  });

  expect(button('Validate').disabled).toBe(true);
  expect(sent('validate')).toHaveLength(1);
  answer.resolve(json({ valid: true, rounds: 50 }));
  await answered('Validate');
});

test('saves name and code and enables a start of exactly that version', async () => {
  await show();
  writeCode('mine');

  await save();

  expect(sent('save')).toEqual([
    { operation: 'save', body: '{"name":"Mine","code":"mine"}' },
  ]);
  expect(startButton().disabled).toBe(false);
  fireEvent.click(startButton());
  await waitFor(() => {
    expect(onStarted).toHaveBeenCalledWith('m');
  });
  expect(sent('start')[0]?.body).toContain('["mine","a"]');
});

test.each([
  [
    'the name',
    () => {
      writeName('Other');
    },
    () => {
      writeName('Mine');
    },
  ],
  [
    'the code',
    () => {
      writeCode('other');
    },
    () => {
      writeCode(STARTER_STRATEGY);
    },
  ],
])(
  'keeps Start disabled while %s differs from the saved one',
  async (_, change, restore) => {
    await show();
    await save();

    change();
    expect(startButton().disabled).toBe(true);
    expect(screen.getByText(NOT_SAVED)).toBeDefined();

    restore();
    expect(startButton().disabled).toBe(false);
  },
);

test('keeps Start disabled when the code was changed during the save', async () => {
  const answer = deferred();
  server.save = () => answer.promise;
  await show();
  writeName('Mine');
  fireEvent.click(button('Save'));

  writeCode('edited while saving');
  answer.resolve(json({ versionId: 'mine', versionNumber: 2 }, 201));
  await waitFor(() => {
    expect(saving()).toBe('Saved as version 2.');
  });

  expect(startButton().disabled).toBe(true);
  writeCode(STARTER_STRATEGY);
  expect(startButton().disabled).toBe(false);
});

test('clears the saved version and loads the bots again when a strategy is gone', async () => {
  server.start = () => json({}, 404);
  await show();
  await save();
  const loads = sent('bots').length;

  fireEvent.click(startButton());

  await screen.findByText(GONE);
  await botsShown();
  expect(sent('bots')).toHaveLength(loads + 1);
  expect(startButton().disabled).toBe(true);
  expect(screen.getByText(NOT_SAVED)).toBeDefined();
  expect(window.sessionStorage.getItem('strategyDraft')).not.toContain(
    'versionId',
  );
});

test('shows a failed validation with its round in the panel under the editor', async () => {
  server.validate = () =>
    json({ valid: false, problem: { code: 'LIMIT_EXCEEDED', round: 7 } });
  await show();

  fireEvent.click(button('Validate'));

  await waitFor(() => {
    expect(validation()).toBe(
      'Round 7: the strategy went over a limit: too many statements, too much memory, too many nested calls, or a source or answer that is too long.',
    );
  });
  const panel = screen.getByRole('region', { name: 'Validation' });
  expect(
    textbox('Strategy code').compareDocumentPosition(panel) &
      Node.DOCUMENT_POSITION_FOLLOWING,
  ).not.toBe(0);
});

test('keeps the saved version text after a plain edit', async () => {
  await show();
  await save();

  writeCode('edited');

  expect(saving()).toBe('Saved as version 2.');
});

test('replaces the saved text by the missing strategy text until the next save', async () => {
  server.start = () => json({}, 404);
  await show();
  await save();

  fireEvent.click(startButton());
  await screen.findByText(GONE);
  await botsShown();
  expect(saving()).toBe('');

  savesAs('next', 3);
  fireEvent.click(button('Save'));
  await waitFor(() => {
    expect(saving()).toBe('Saved as version 3.');
  });

  expect(starting()).toBe('');
  expect(startButton().disabled).toBe(false);
});

test.each([
  [400, 'The match was not started. Check the seed and the chosen bots.'],
  [500, 'It is not known whether the match was started. Try again.'],
])(
  'keeps the text of a start answered %i after a new version is saved',
  async (status, text) => {
    server.start = () => json({ message: RAW }, status);
    await show();
    await save();
    fireEvent.click(startButton());
    await waitFor(() => {
      expect(starting()).toBe(text);
    });

    savesAs('next', 3);
    fireEvent.click(button('Save'));
    await waitFor(() => {
      expect(saving()).toBe('Saved as version 3.');
    });

    expect(starting()).toBe(text);
    expect(document.body.innerHTML).not.toContain('PSQLException');
  },
);

test('keeps a version saved during a start that finds the older one missing', async () => {
  const answer = deferred();
  server.start = () => answer.promise;
  await show();
  await save();
  const loads = sent('bots').length;
  fireEvent.click(startButton());

  savesAs('newer', 3);
  fireEvent.click(button('Save'));
  await waitFor(() => {
    expect(saving()).toBe('Saved as version 3.');
  });
  answer.resolve(json({}, 404));
  await waitFor(() => {
    expect(sent('bots')).toHaveLength(loads + 1);
  });
  await waitFor(() => {
    expect(startButton().disabled).toBe(false);
  });

  expect(saving()).toBe('Saved as version 3.');
  expect(starting()).toBe('');
  server.start = working().start;
  fireEvent.click(startButton());
  await waitFor(() => {
    expect(onStarted).toHaveBeenCalledWith('m');
  });
  expect(sent('start').at(-1)?.body).toContain('["newer","a"]');
});

test('restores name, code and saved version after a remount', async () => {
  const view = await show();
  writeCode('mine');
  await save();
  view.unmount();

  await show();

  expect(textbox('Strategy code').value).toBe('mine');
  expect(textbox('Name').value).toBe('Mine');
  expect(startButton().disabled).toBe(false);
});

test('opens an untouched old sample with the starter strategy', async () => {
  window.sessionStorage.setItem(
    'strategyDraft',
    JSON.stringify({ name: 'Mine', code: SAMPLE_STRATEGY }),
  );

  await show();

  expect(textbox('Strategy code').value).toBe(STARTER_STRATEGY);
  expect(textbox('Name').value).toBe('Mine');
});

test('writes and saves when the storage refuses everything', async () => {
  const refused = () => {
    throw new DOMException('refused', 'SecurityError');
  };
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(refused);
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(refused);
  await show();
  expect(textbox('Strategy code').value).toBe(STARTER_STRATEGY);

  writeCode('mine');
  await save();

  expect(startButton().disabled).toBe(false);
});

const trigger: Record<Operation, () => void> = {
  bots: () => undefined,
  validate: () => {
    fireEvent.click(button('Validate'));
  },
  save: () => {
    fireEvent.click(button('Save'));
  },
  start: () => {
    fireEvent.click(startButton());
  },
  enter: () => {
    fireEvent.click(button('Submit to a tournament'));
  },
};

const FAILURES: [string, Answer][] = [
  ['an error body', () => json({ message: RAW }, 500)],
  ['a failed connection', () => Promise.reject(new TypeError(RAW))],
];

test.each<[Operation, string]>([
  ['bots', 'The house bots could not be loaded.'],
  ['validate', 'The strategy could not be checked. Try again.'],
  [
    'save',
    'It is not known whether the strategy was saved. Save again; that can add one more version.',
  ],
  ['start', 'It is not known whether the match was started. Try again.'],
  ['enter', 'It is not known whether the tournament was started. Try again.'],
])(
  'shows a fixed text and no raw one when %s fails',
  async (operation, text) => {
    for (const [, failure] of FAILURES) {
      server[operation] = failure;
      render(<StrategyEditor onStarted={onStarted} onEntered={onEntered} />);
      if (operation !== 'bots') await botsShown();
      if (operation === 'start' || operation === 'enter') {
        Object.assign(server, { save: working().save });
        await save();
      }

      trigger[operation]();

      // Both forms tell that the house bots are missing.
      await screen.findAllByText(text);
      expect(document.body.innerHTML).not.toContain('PSQLException');
      expect(document.body.innerHTML).not.toContain('db-internal');
      cleanup();
      window.sessionStorage.clear();
    }
  },
);

test('loads the house bots once for both forms', async () => {
  await show();

  expect(tournament().getByRole('checkbox', { name: 'Alpha' })).toBeDefined();
  expect(sent('bots')).toHaveLength(1);
});

test('submits exactly the saved version to a tournament and tells its ID', async () => {
  await show();
  await save();

  fireEvent.click(button('Submit to a tournament'));

  await waitFor(() => {
    expect(onEntered).toHaveBeenCalledWith('t1');
  });
  expect(sent('enter')[0]?.body).toContain('["mine","a"]');
  expect(onStarted).not.toHaveBeenCalled();
});

test('keeps the submission disabled while the code differs from the saved one', async () => {
  await show();
  await save();

  writeCode('other');

  expect(button('Submit to a tournament').disabled).toBe(true);
});

test('clears the saved version when the tournament misses a strategy', async () => {
  server.enter = () => json({}, 404);
  await show();
  await save();

  fireEvent.click(button('Submit to a tournament'));

  await screen.findByText(
    'An entered strategy no longer exists. Save the strategy again.',
  );
  await botsShown();
  expect(startButton().disabled).toBe(true);
  expect(window.sessionStorage.getItem('strategyDraft')).not.toContain(
    'versionId',
  );
});
