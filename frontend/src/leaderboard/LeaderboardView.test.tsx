import { cleanup, render, screen, within } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { LeaderboardView } from './LeaderboardView';

const RAW =
  'org.postgresql.util.PSQLException: ERROR: relation "rating" does not exist at db:5432';
const OPENING = 'Opening the leaderboard.';
const EMPTY = 'No strategy has a rating yet.';
const NOT_LOADED = 'The leaderboard could not be loaded. Trying again.';
const NOT_NEWEST = 'The newest ratings could not be loaded. Trying again.';

const json = (body: unknown) => new Response(JSON.stringify(body));

type Answer = () => Response | Promise<Response>;

const serverError: Answer = () => new Response(RAW, { status: 500 });
const noConnection: Answer = () => Promise.reject(new TypeError(RAW));

const entry = (name: string, origin: string, ratings: number[]) => ({
  versionId: name,
  name,
  origin,
  versionNumber: 2,
  rating: ratings.at(-1),
  history: ratings.map((rating, index) => ({
    tournamentId: `t${String(index + 1)}`,
    rating,
  })),
});
const ENTRIES = [
  entry('Alpha', 'HOUSE', [1000, 1016, 1004, 1004]),
  entry('Mine', 'PLAYER', [990]),
];

const server: { leaderboard: Answer } = { leaderboard: () => json(ENTRIES) };
const requests: string[] = [];

beforeEach(() => {
  server.leaderboard = () => json(ENTRIES);
  vi.useFakeTimers();
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('fetch', async (url: string) => {
    requests.push(url);
    return server.leaderboard();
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
  const view = render(<LeaderboardView />);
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
      Array.from(row.children, (cell) => cell.textContent).slice(0, 4),
    );
const rowOf = (index: number) => {
  const row = screen.getAllByRole('row')[index + 1];
  if (!row) throw new Error('no such row');
  return row;
};
const drawing = (index: number) => rowOf(index).querySelector('svg');

test('ranks the strategies in the order of the answer', async () => {
  await show();

  expect(screen.getByRole('table', { name: 'Ratings' })).toBeDefined();
  expect(rows()).toEqual([
    ['1', 'Alpha, version 2', 'House bot', '1004'],
    ['2', 'Mine, version 2', 'Player', '990'],
  ]);
  expect(status()).toEqual([]);
});

test('lists each rating with its change and a link to the tournament', async () => {
  await show();

  const row = within(rowOf(0));
  expect(row.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
    '1000 Open tournament',
    '1016 (+16) Open tournament',
    '1004 (-12) Open tournament',
    '1004 (0) Open tournament',
  ]);
  const links = row.getAllByRole('link', { hidden: true });
  expect(links.map((link) => link.getAttribute('href'))).toEqual([
    '?tournament=t1',
    '?tournament=t2',
    '?tournament=t3',
    '?tournament=t4',
  ]);
  expect(links[1]?.getAttribute('aria-label')).toBe(
    'Open tournament 2 of Alpha, version 2',
  );
  expect(rowOf(0).querySelector('summary')?.getAttribute('aria-label')).toBe(
    'Ratings of Alpha, version 2',
  );
});

test('draws the history as a line that rises with the rating', async () => {
  await show();

  const points = drawing(0)?.querySelector('polyline')?.getAttribute('points');
  const heights = points
    ?.split(' ')
    .map((point) => Number(point.split(',')[1]));
  expect(heights).toEqual([17, 3, expect.closeTo(13.5), expect.closeTo(13.5)]);
  expect(drawing(0)?.getAttribute('aria-hidden')).toBe('true');
});

test('draws one rating as a point in the middle', async () => {
  await show();

  const point = drawing(1)?.querySelector('circle');
  expect(point?.getAttribute('cx')).toBe('40');
  expect(point?.getAttribute('cy')).toBe('10');
  expect(drawing(1)?.querySelector('polyline')).toBeNull();
});

test('draws equal ratings as a level line in the middle', async () => {
  server.leaderboard = () => json([entry('Mine', 'PLAYER', [1000, 1000])]);

  await show();

  expect(drawing(0)?.querySelector('polyline')?.getAttribute('points')).toBe(
    '3,10 77,10',
  );
});

test('says that the leaderboard is opened until the first answer', async () => {
  server.leaderboard = () => new Promise<Response>(() => undefined);

  await show();

  expect(status()).toEqual([OPENING]);
  expect(screen.queryByRole('table')).toBeNull();
});

test('says that no strategy has a rating yet', async () => {
  server.leaderboard = () => json([]);

  await show();

  expect(status()).toEqual([EMPTY]);
  expect(screen.queryByRole('table')).toBeNull();
});

test('shows a new rating without a reload, two seconds after the last answer', async () => {
  await show();
  server.leaderboard = () => json([entry('Mine', 'PLAYER', [990, 1030])]);

  await after(1999);
  expect(requests).toHaveLength(1);
  await after(1);

  expect(rows()).toEqual([['1', 'Mine, version 2', 'Player', '1030']]);
  await after(2000);
  expect(requests).toHaveLength(3);
});

test.each([
  ['a server error', serverError],
  ['a failed connection', noConnection],
])('shows a fixed text after a first %s and recovers', async (_, failure) => {
  server.leaderboard = failure;

  await show();

  expect(status()).toEqual([NOT_LOADED]);
  expect(document.body.innerHTML).not.toMatch(
    /PSQLException|db:5432|does not exist/,
  );
  server.leaderboard = () => json(ENTRIES);
  await after(2000);
  expect(status()).toEqual([]);
  expect(rows()).toHaveLength(2);
});

test.each([
  ['a server error', serverError],
  ['a failed connection', noConnection],
])(
  'keeps the last ratings over a later %s and recovers',
  async (_, failure) => {
    await show();
    server.leaderboard = failure;

    await after(2000);

    expect(status()).toEqual([NOT_NEWEST]);
    expect(rows()).toHaveLength(2);
    expect(document.body.innerHTML).not.toMatch(
      /PSQLException|db:5432|does not exist/,
    );
    server.leaderboard = () => json(ENTRIES);
    await after(2000);
    expect(status()).toEqual([]);
  },
);

test('asks no more when an answer arrives after it was taken off the page', async () => {
  let resolve: (response: Response) => void = () => undefined;
  server.leaderboard = () =>
    new Promise<Response>((settle) => {
      resolve = settle;
    });
  const view = await show();

  view.unmount();
  resolve(json(ENTRIES));
  await after(10_000);

  expect(requests).toHaveLength(1);
});

test('asks no more after it is taken off the page', async () => {
  const view = await show();

  view.unmount();
  await after(10_000);

  expect(requests).toHaveLength(1);
});
