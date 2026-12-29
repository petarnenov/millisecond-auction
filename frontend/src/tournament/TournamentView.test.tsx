import { cleanup, render, screen, within } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { TournamentView } from './TournamentView';

const RAW =
  'org.postgresql.util.PSQLException: ERROR: relation "tournament" does not exist at db:5432';
const RUNNING_TEXT = 'The tournament is running.';
const ENDED_TEXT = 'The tournament has ended.';
const OPENING = 'Opening the tournament.';
const UNKNOWN = 'There is no such tournament.';
const NOT_LOADED = 'The tournament could not be loaded. Trying again.';
const NOT_NEWEST = 'The newest state could not be loaded. Trying again.';
const NO_NAMES = 'The names of the strategies are not loaded.';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

type Answer = () => Response | Promise<Response>;

const serverError: Answer = () => new Response(RAW, { status: 500 });
const noConnection: Answer = () => Promise.reject(new TypeError(RAW));

const strategy = (versionId: string, name: string, versionNumber: number) => ({
  origin: 'PLAYER',
  versionId,
  name,
  versionNumber,
});
const MINE = strategy('mine', 'Mine', 2);
const ALPHA = strategy('a', 'Alpha', 1);
const rated = (version: object) => ({ ...version, rating: 1000, history: [] });

const match = (
  matchId: string,
  status: string,
  winners: string[] = [],
  strategyVersionIds = ['mine', 'a'],
) => ({ matchId, status, strategyVersionIds, winners });

const tournament =
  (status: string, ...matches: object[]) =>
  () =>
    json({ status, matches });

const running = tournament('RUNNING', match('m1', 'RUNNING'));
const finished = tournament('FINISHED', match('m1', 'FINISHED', ['mine']));

const server: {
  tournament: Answer;
  strategies: Answer;
  leaderboard: Answer;
} = { tournament: running, strategies: running, leaderboard: running };
const requests: string[] = [];

beforeEach(() => {
  server.tournament = running;
  server.strategies = () => json([MINE, ALPHA]);
  server.leaderboard = () => json([]);
  vi.useFakeTimers();
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('fetch', async (url: string) => {
    requests.push(url);
    if (url === '/api/strategies') return server.strategies();
    if (url === '/api/leaderboard') return server.leaderboard();
    return server.tournament();
  });
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  requests.length = 0;
});

const after = (millis: number) =>
  act(() => vi.advanceTimersByTimeAsync(millis));

async function show() {
  const view = render(<TournamentView tournamentId="t1" />);
  await after(0);
  return view;
}

const status = () =>
  Array.from(
    screen.getByRole('status').querySelectorAll('p'),
    (line) => line.textContent,
  );
const rows = () =>
  screen
    .getAllByRole('row')
    .slice(1)
    .map((row) =>
      Array.from(row.querySelectorAll('th, td'), (cell) => cell.textContent),
    );
const tournamentReads = () =>
  requests.filter((url) => url === '/api/tournaments/t1').length;
const expectNoRawText = () => {
  expect(document.body.innerHTML).not.toMatch(
    /PSQLException|db:5432|does not exist/,
  );
};

test('lists the matches in the order of the answer with names, results and links', async () => {
  server.tournament = tournament(
    'RUNNING',
    match('m3', 'RUNNING'),
    match('m1', 'FINISHED', ['a']),
    match('m2', 'FINISHED'),
    match('m4', 'FINISHED', ['mine', 'a']),
    match('m5', 'VOID'),
  );

  await show();

  const mine = 'Mine, version 2';
  const alpha = 'Alpha, version 1';
  expect(rows()).toEqual([
    ['1', mine, alpha, 'Waiting or playing', 'Watch live'],
    ['2', mine, alpha, 'Alpha won', 'Open replay'],
    ['3', mine, alpha, 'Draw', 'Open replay'],
    ['4', mine, alpha, 'Draw', 'Open replay'],
    ['5', mine, alpha, 'No result', ''],
  ]);
  expect(
    screen
      .getAllByRole('link')
      .map((link) => [
        link.getAttribute('aria-label'),
        link.getAttribute('href'),
      ]),
  ).toEqual([
    ['Watch live of match 1', '?match=m3'],
    ['Open replay of match 2', '?match=m1'],
    ['Open replay of match 3', '?match=m2'],
    ['Open replay of match 4', '?match=m4'],
  ]);
  expect(screen.getByRole('table', { name: 'Schedule' })).toBeDefined();
});

test('shows that the tournament is opened until the first answer', async () => {
  server.tournament = () => new Promise<Response>(() => undefined);

  await show();

  expect(status()).toEqual([OPENING]);
  expect(screen.queryByRole('table')).toBeNull();
});

test('changes from running to finished without a reload and then stops asking', async () => {
  await show();
  expect(status()).toEqual([RUNNING_TEXT]);
  server.tournament = finished;

  await after(999);
  expect(tournamentReads()).toBe(1);
  await after(1);

  expect(status()).toEqual([ENDED_TEXT]);
  expect(rows()[0]?.[3]).toBe('Mine won');
  const sent = requests.length;
  await after(10_000);
  expect(requests).toHaveLength(sent);
});

test('asks no more after it is taken off the page', async () => {
  const view = await show();

  view.unmount();
  await after(10_000);

  expect(tournamentReads()).toBe(1);
});

test.each([
  ['a server error', serverError],
  ['a failed connection', noConnection],
])('keeps the last state over %s and recovers', async (_, failure) => {
  await show();
  server.tournament = failure;

  await after(1000);

  expect(status()).toEqual([RUNNING_TEXT, NOT_NEWEST]);
  expect(rows()).toHaveLength(1);
  expectNoRawText();
  server.tournament = finished;
  await after(1000);
  expect(status()).toEqual([ENDED_TEXT]);
});

test.each([
  ['a server error', serverError],
  ['a failed connection', noConnection],
])('says after %s that the tournament is not loaded', async (_, failure) => {
  server.tournament = failure;

  await show();

  expect(status()).toEqual([OPENING, NOT_LOADED]);
  expectNoRawText();
  server.tournament = running;
  await after(1000);
  expect(status()).toEqual([RUNNING_TEXT]);
});

test.each([400, 404])(
  'takes %i as an unknown tournament and asks no more',
  async (code) => {
    server.tournament = () => new Response(RAW, { status: code });

    await show();
    await after(10_000);

    expect(status()).toEqual([UNKNOWN]);
    expect(screen.queryByRole('table')).toBeNull();
    expect(tournamentReads()).toBe(1);
    expectNoRawText();
  },
);

test.each<['strategies' | 'leaderboard', Answer]>([
  ['strategies', serverError],
  ['strategies', noConnection],
  ['leaderboard', serverError],
  ['leaderboard', noConnection],
])(
  'names the bots by seat while the %s cannot be read, then by name',
  async (source, failure) => {
    const working = server[source];
    server[source] = failure;
    server.tournament = tournament(
      'RUNNING',
      match('m1', 'FINISHED', ['gone'], ['mine', 'gone']),
    );

    await show();

    expect(status()).toEqual([RUNNING_TEXT, NO_NAMES]);
    expect(rows()[0]?.slice(1, 4)).toEqual(['Bot 1', 'Bot 2', 'Bot 2 won']);
    expectNoRawText();
    server[source] = working;
    await after(1000);
    expect(status()).toEqual([RUNNING_TEXT]);
    expect(rows()[0]?.slice(1, 4)).toEqual([
      'Mine, version 2',
      'Earlier version',
      'Earlier version won',
    ]);
  },
);

test('names a replaced version once it is rated at the end', async () => {
  const replaced = tournament(
    'RUNNING',
    match('m1', 'RUNNING', [], ['old', 'a']),
  );
  server.tournament = replaced;
  await show();
  expect(rows()[0]?.[1]).toBe('Earlier version');

  server.leaderboard = () => json([rated(strategy('old', 'Mine', 1))]);
  server.tournament = tournament(
    'FINISHED',
    match('m1', 'FINISHED', ['old'], ['old', 'a']),
  );
  await after(1000);

  expect(rows()[0]?.slice(1, 4)).toEqual([
    'Mine, version 1',
    'Alpha, version 1',
    'Mine won',
  ]);
});

test('keeps the known names when they cannot be read again at the end', async () => {
  server.tournament = tournament(
    'RUNNING',
    match('m1', 'RUNNING', [], ['old', 'a']),
  );
  await show();
  server.strategies = serverError;
  server.tournament = tournament(
    'FINISHED',
    match('m1', 'FINISHED', ['old'], ['old', 'a']),
  );

  await after(1000);

  expect(status()).toEqual([ENDED_TEXT, NO_NAMES]);
  expect(rows()[0]?.slice(1, 4)).toEqual([
    'Bot 1',
    'Alpha, version 1',
    'Bot 1 won',
  ]);
  expect(within(screen.getByRole('table')).getByRole('link')).toBeDefined();
});

/** An answer that arrives when the test says so. */
function late() {
  let resolve: (response: Response) => void = () => undefined;
  const response = new Promise<Response>((settle) => {
    resolve = settle;
  });
  return { answer: () => response, resolve };
}

test('asks no more when an answer arrives after it was taken off the page', async () => {
  const slow = late();
  server.tournament = slow.answer;
  const view = await show();

  view.unmount();
  slow.resolve(json({ status: 'RUNNING', matches: [] }));
  await after(10_000);

  expect(tournamentReads()).toBe(1);
});

test('drops names that were asked for before the end and arrive after it', async () => {
  const slow = late();
  server.strategies = slow.answer;
  await show();
  server.strategies = () => json([MINE, ALPHA]);
  server.tournament = finished;
  await after(1000);

  slow.resolve(json([strategy('mine', 'Outdated', 1), ALPHA]));
  await after(0);

  expect(rows()[0]?.[1]).toBe('Mine, version 2');
});
