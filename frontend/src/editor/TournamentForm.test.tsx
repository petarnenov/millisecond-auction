import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { NO_THINKING_FEE } from '../opening/matchDefaults';
import { PracticeForm } from './PracticeForm';
import { TournamentForm } from './TournamentForm';
import { useHouseBots } from './useHouseBots';

const RAW =
  'org.postgresql.util.PSQLException: ERROR: relation "tournament" does not exist at db:5432';
const HOUSE = [
  { origin: 'HOUSE', versionId: 'a', name: 'Alpha' },
  { origin: 'HOUSE', versionId: 'b', name: 'Beta' },
  { origin: 'HOUSE', versionId: 'c', name: 'Gamma' },
];
const INVALID =
  'The tournament was not started. Check the seed and the chosen bots.';
const GONE = 'An entered strategy no longer exists. Save the strategy again.';
const UNKNOWN =
  'It is not known whether the tournament was started. Try again.';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

type Answer = () => Response | Promise<Response>;

const server: { start: Answer } = { start: () => json({}) };
const posted: { url: string; body: unknown }[] = [];
let loads = 0;
const onStarted = vi.fn();
const onVersionGone = vi.fn();

beforeEach(() => {
  server.start = () => json({ tournamentId: 't1' }, 201);
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    if (init.method !== 'POST') {
      loads += 1;
      return json(HOUSE);
    }
    posted.push({ url, body: JSON.parse(init.body as string) as unknown });
    return server.start();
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

interface HarnessProps {
  readonly playableVersionId: string | undefined;
  readonly withPractice: boolean;
}

function Harness({ playableVersionId, withPractice }: HarnessProps) {
  const startProps = {
    houseBots: useHouseBots(),
    playableVersionId,
    savedVersionId: playableVersionId,
    onVersionGone,
    onStarted,
  };
  return (
    <>
      {withPractice && <PracticeForm {...startProps} />}
      <TournamentForm {...startProps} />
    </>
  );
}

async function show({
  playableVersionId = 'mine',
  withPractice = false,
}: { playableVersionId?: string | null; withPractice?: boolean } = {}) {
  render(
    <Harness
      playableVersionId={playableVersionId ?? undefined}
      withPractice={withPractice}
    />,
  );
  await screen.findAllByRole('checkbox', { name: /Gamma/ });
}

const button = () =>
  screen.getByRole<HTMLButtonElement>('button', {
    name: 'Submit to a tournament',
  });
const writeSeed = (text: string) => {
  fireEvent.change(screen.getByRole('textbox', { name: 'Seed' }), {
    target: { value: text },
  });
};
const toggle = (name: string) => {
  fireEvent.click(screen.getByRole('checkbox', { name }));
};
const submit = async () => {
  await act(async () => {
    fireEvent.click(button());
    // A macrotask, so that every step of reading the answer has run.
    await new Promise((resolve) => setTimeout(resolve));
  });
};

test('posts the player first, the chosen bots in shown order, the seed and no thinking fee', async () => {
  await show();
  toggle('Alpha');
  toggle('Beta');
  toggle('Alpha');
  writeSeed('42');

  await submit();

  expect(posted).toEqual([
    {
      url: '/api/tournaments',
      body: {
        strategyVersionIds: ['mine', 'a', 'c'],
        seed: 42,
        thinkingFee: NO_THINKING_FEE,
      },
    },
  ]);
  expect(onStarted).toHaveBeenCalledExactlyOnceWith('t1');
});

test('says what a submission means', async () => {
  await show();

  expect(
    screen.getByText(
      'Your strategy and the chosen house bots enter a tournament, in which every pair plays one match. Tournament matches have no thinking fee.',
    ),
  ).toBeDefined();
});

test('names no seat, while the practice form beside it keeps them', async () => {
  await show({ withPractice: true });

  const labels = screen
    .getAllByRole('checkbox')
    .map((box) => box.parentElement?.textContent);
  expect(labels).toEqual([
    'Alpha (Bot 2)',
    'Beta (Bot 3)',
    'Gamma (Bot 4)',
    'Alpha',
    'Beta',
    'Gamma',
  ]);
});

test('asks for a saved strategy before a submission', async () => {
  await show({ playableVersionId: null });

  expect(button().disabled).toBe(true);
  expect(
    screen.getByText('Save the strategy with this name and code to submit it.'),
  ).toBeDefined();
});

test('asks for a house bot when none is chosen', async () => {
  await show();

  toggle('Alpha');
  toggle('Beta');
  toggle('Gamma');

  expect(button().disabled).toBe(true);
  expect(screen.getByText('Choose at least one house bot.')).toBeDefined();
});

test('asks for a whole number as the seed', async () => {
  await show();

  writeSeed('1.5');

  expect(button().disabled).toBe(true);
  expect(screen.getByText('Enter a whole number as the seed.')).toBeDefined();
});

test('posts one tournament on a double click and stays disabled after it', async () => {
  let resolve: (response: Response) => void = () => undefined;
  server.start = () =>
    new Promise<Response>((settle) => {
      resolve = settle;
    });
  await show();

  act(() => {
    fireEvent.click(button());
    fireEvent.click(button());
  });
  await act(async () => {
    resolve(json({ tournamentId: 't1' }, 201));
    await new Promise((settle) => setTimeout(settle));
  });

  expect(posted).toHaveLength(1);
  expect(onStarted).toHaveBeenCalledOnce();
  expect(button().disabled).toBe(true);
});

test.each<[string, string, Answer]>([
  ['a 400', INVALID, () => json({ message: RAW }, 400)],
  ['a 500', UNKNOWN, () => new Response(RAW, { status: 500 })],
  ['a failed connection', UNKNOWN, () => Promise.reject(new TypeError(RAW))],
])('shows a fixed text and no raw one for %s', async (_, text, answer) => {
  server.start = answer;
  await show();

  await submit();

  expect(screen.getByText(text)).toBeDefined();
  expect(document.body.innerHTML).not.toMatch(/PSQLException|db:5432/);
  expect(onStarted).not.toHaveBeenCalled();
  expect(onVersionGone).not.toHaveBeenCalled();
  expect(button().disabled).toBe(false);
});

test('gives up the version and loads the bots again when a strategy is missing', async () => {
  server.start = () => json({ message: RAW }, 404);
  await show();

  await submit();

  expect(screen.getByText(GONE)).toBeDefined();
  expect(onVersionGone).toHaveBeenCalledExactlyOnceWith('mine');
  expect(loads).toBe(2);
  expect(document.body.innerHTML).not.toContain('PSQLException');
});
