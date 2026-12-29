import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
} from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { PracticeForm } from './PracticeForm';
import { useHouseBots } from './useHouseBots';

const NOT_SAVED = 'Save the strategy with this name and code to start a match.';
const NO_BOT = 'Choose at least one house bot.';
const NO_SEED = 'Enter a whole number as the seed.';
const NOT_LOADED = 'The house bots could not be loaded.';
const INVALID =
  'The match was not started. Check the seed and the chosen bots.';
const GONE = 'A chosen strategy no longer exists. Save the strategy again.';
const UNKNOWN = 'It is not known whether the match was started. Try again.';

const HOUSE = [
  { origin: 'HOUSE', versionId: 'a', name: 'Alpha' },
  { origin: 'HOUSE', versionId: 'b', name: 'Beta' },
  { origin: 'HOUSE', versionId: 'c', name: 'Gamma' },
];

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

type Answer = () => Response | Promise<Response>;

const server: { bots: Answer; match: Answer } = {
  bots: () => json(HOUSE),
  match: () => json({ matchId: 'm' }, 201),
};
const posted: string[] = [];
let loads = 0;
const onStarted = vi.fn();
const onVersionGone = vi.fn();

beforeEach(() => {
  server.bots = () => json(HOUSE);
  server.match = () => json({ matchId: 'm' }, 201);
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('fetch', (_: string, init: RequestInit = {}) => {
    if (init.method !== 'POST') {
      loads += 1;
      return Promise.resolve(server.bots());
    }
    posted.push(typeof init.body === 'string' ? init.body : '');
    return Promise.resolve(server.match());
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  posted.length = 0;
  loads = 0;
  onStarted.mockReset();
  onVersionGone.mockReset();
});

function deferred() {
  let resolve: (response: Response) => void = () => undefined;
  const promise = new Promise<Response>((settle) => {
    resolve = settle;
  });
  return { promise, resolve };
}

function Harness({
  playableVersionId,
}: {
  readonly playableVersionId: string | undefined;
}) {
  return (
    <PracticeForm
      houseBots={useHouseBots()}
      playableVersionId={playableVersionId}
      savedVersionId={playableVersionId}
      onVersionGone={onVersionGone}
      onStarted={onStarted}
    />
  );
}

const form = (playableVersionId: string | undefined) => (
  <Harness playableVersionId={playableVersionId} />
);

async function show(playableVersionId: string | undefined = 'mine') {
  const view = render(form(playableVersionId));
  await screen.findByRole('checkbox', { name: /Alpha/ });
  return view;
}

const button = () =>
  screen.getByRole<HTMLButtonElement>('button', {
    name: 'Start practice match',
  });
const seed = () =>
  screen.getByRole<HTMLInputElement>('textbox', { name: 'Seed' });
const type = (text: string) => {
  fireEvent.change(seed(), { target: { value: text } });
};
const toggle = (name: RegExp) => {
  fireEvent.click(screen.getByRole('checkbox', { name }));
};
const restore = (persisted: boolean) => {
  act(() => {
    window.dispatchEvent(Object.assign(new Event('pageshow'), { persisted }));
  });
};

test('seats the player first and every house bot after it, all chosen', async () => {
  await show();

  const boxes = screen.getAllByRole<HTMLInputElement>('checkbox');
  expect(boxes.map((box) => box.checked)).toEqual([true, true, true]);
  expect(boxes.map((box) => box.parentElement?.textContent)).toEqual([
    'Alpha (Bot 2)',
    'Beta (Bot 3)',
    'Gamma (Bot 4)',
  ]);
  expect(screen.getByRole('group', { name: 'House bots' })).toBeDefined();
  expect(
    screen.getByText(
      'Your strategy plays as Bot 1. Practice matches have no thinking fee.',
    ),
  ).toBeDefined();
});

test('starts with the player first, the chosen bots in shown order, the seed and no fee', async () => {
  await show();
  toggle(/Alpha/);
  toggle(/Beta/);
  toggle(/Alpha/);
  type('42');

  fireEvent.click(button());

  await waitFor(() => {
    expect(onStarted).toHaveBeenCalledWith('m');
  });
  expect(posted).toEqual([
    '{"strategyVersionIds":["mine","a","c"],"seed":42,"thinkingFee":{"credits":0,"instructions":1}}',
  ]);
  expect(screen.getByRole('checkbox', { name: 'Gamma (Bot 3)' })).toBeDefined();
  expect(screen.getByRole('checkbox', { name: 'Beta' })).toBeDefined();
});

test('prefills a whole random seed', async () => {
  vi.spyOn(Math, 'random').mockReturnValue(0.75);

  await show();

  expect(seed().value).toBe(String(Math.round(0.5 * Number.MAX_SAFE_INTEGER)));
  vi.restoreAllMocks();
});

test.each([
  '',
  '   ',
  'abc',
  '1.5',
  '9007199254740992',
  '-9007199254740992',
  'Infinity',
])('refuses the seed "%s"', async (text) => {
  await show();

  type(text);

  expect(button().disabled).toBe(true);
  expect(screen.getByText(NO_SEED)).toBeDefined();
});

test.each(['0', '-5', '9007199254740991', '-9007199254740991'])(
  'accepts the seed %s',
  async (text) => {
    await show();

    type(text);

    expect(button().disabled).toBe(false);
    expect(screen.queryByText(NO_SEED)).toBeNull();
  },
);

test('asks for a saved strategy before a start', async () => {
  render(form(undefined));
  await screen.findByRole('checkbox', { name: /Alpha/ });

  expect(button().disabled).toBe(true);
  expect(screen.getByText(NOT_SAVED)).toBeDefined();
});

test('asks for a house bot when none is chosen', async () => {
  await show();

  toggle(/Alpha/);
  toggle(/Beta/);
  toggle(/Gamma/);

  expect(button().disabled).toBe(true);
  expect(screen.getByText(NO_BOT)).toBeDefined();
});

test.each([
  [400, INVALID, 0],
  [404, GONE, 1],
  [500, UNKNOWN, 0],
  [201, UNKNOWN, 0],
])('tells the outcome of the start answer %i', async (status, text, gone) => {
  server.match = () => json({}, status);
  await show();

  fireEvent.click(button());

  await screen.findByText(text);
  expect(onStarted).not.toHaveBeenCalled();
  expect(onVersionGone.mock.calls).toEqual(gone ? [['mine']] : []);
  await screen.findByRole('checkbox', { name: /Alpha/ });
  expect(loads).toBe(1 + gone);
  expect(button().disabled).toBe(false);
});

test('starts one match on a double click and stays disabled after success', async () => {
  const answer = deferred();
  server.match = () => answer.promise;
  await show();

  act(() => {
    fireEvent.click(button());
    // Not yet drawn as disabled, so only the request guard stops the second.
    expect(button().disabled).toBe(false);
    fireEvent.click(button());
  });
  expect(button().disabled).toBe(true);
  answer.resolve(json({ matchId: 'm' }, 201));

  await waitFor(() => {
    expect(onStarted).toHaveBeenCalledOnce();
  });
  expect(posted).toHaveLength(1);
  expect(button().disabled).toBe(true);
});

test.each([
  [true, false],
  [false, true],
])(
  'after a pageshow with persisted %s Start is disabled: %s',
  async (persisted, disabled) => {
    await show();
    fireEvent.click(button());
    await waitFor(() => {
      expect(onStarted).toHaveBeenCalled();
    });

    restore(persisted);

    expect(button().disabled).toBe(disabled);
  },
);

test.each<[string, Answer]>([
  ['the request fails', () => json({}, 503)],
  ['there is no strategy', () => json([])],
  [
    'there is no house strategy',
    () => json([{ origin: 'PLAYER', versionId: 'u', name: 'Mine' }]),
  ],
])('offers to load the house bots again when %s', async (_, bots) => {
  server.bots = bots;
  render(form('mine'));
  await screen.findByText(NOT_LOADED);
  expect(button().disabled).toBe(true);
  server.bots = () => json(HOUSE);

  fireEvent.click(screen.getByRole('button', { name: 'Load again' }));

  expect(screen.getByText('Loading the house bots.')).toBeDefined();
  await screen.findByRole('checkbox', { name: 'Alpha (Bot 2)' });
  expect(screen.queryByText(NOT_LOADED)).toBeNull();
  expect(button().disabled).toBe(false);
});

test.each([
  [201, { matchId: 'm' }],
  [404, {}],
])(
  'does nothing for a start answer %i that arrives after unmount',
  async (status, body) => {
    const answer = deferred();
    server.match = () => answer.promise;
    const view = await show();
    fireEvent.click(button());

    view.unmount();
    await act(async () => {
      answer.resolve(json(body, status));
      // A macrotask, so that every step of reading the answer has run.
      await new Promise((resolve) => setTimeout(resolve));
    });

    expect(onStarted).not.toHaveBeenCalled();
    expect(onVersionGone).not.toHaveBeenCalled();
    expect(loads).toBe(1);
  },
);
