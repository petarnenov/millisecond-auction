import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import {
  readLeaderboard,
  readTournament,
  startTournament,
} from './tournamentApi';

const RAW = 'org.postgresql.util.PSQLException: refused at db:5432';
const UNAVAILABLE = { kind: 'unavailable' };

const fetch = vi.fn<(url: string, init: RequestInit) => Promise<Response>>();
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });
const answers = (response: Response) => fetch.mockResolvedValue(response);
const { signal } = new AbortController();

beforeEach(() => {
  vi.stubGlobal('fetch', fetch);
});

afterEach(() => {
  vi.unstubAllGlobals();
  fetch.mockReset();
});

const NEW_TOURNAMENT = {
  strategyVersionIds: ['a', 'b'],
  seed: 7,
  thinkingFee: { credits: 0, instructions: 1 },
};
const MATCH = {
  matchId: 'm',
  status: 'FINISHED',
  strategyVersionIds: ['a', 'b'],
  winners: ['b'],
};
const TOURNAMENT = { status: 'RUNNING', matches: [MATCH] };
const ENTRY = {
  versionId: 'a',
  name: 'Alpha',
  origin: 'HOUSE',
  versionNumber: 1,
  rating: 1016,
  history: [{ tournamentId: 't1', rating: 1016 }],
};

const start = () => startTournament(NEW_TOURNAMENT);
const read = () => readTournament('t1', signal);
const rank = () => readLeaderboard(signal);

test('posts the new tournament and answers with its ID', async () => {
  answers(json({ tournamentId: 't1' }, 201));

  expect(await start()).toEqual({ kind: 'ok', value: 't1' });
  expect(fetch).toHaveBeenCalledWith('/api/tournaments', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: '{"strategyVersionIds":["a","b"],"seed":7,"thinkingFee":{"credits":0,"instructions":1}}',
  });
});

test('reads a tournament at its encoded address', async () => {
  answers(json(TOURNAMENT));

  expect(await readTournament('a/b?c', signal)).toEqual({
    kind: 'ok',
    value: TOURNAMENT,
  });
  expect(fetch).toHaveBeenCalledWith('/api/tournaments/a%2Fb%3Fc', { signal });
});

test.each([
  ['RUNNING', []],
  ['VOID', []],
  ['FINISHED', ['a', 'b']],
])('reads a %s match with the winners %j', async (status, winners) => {
  const body = {
    status: 'FINISHED',
    matches: [{ ...MATCH, status, winners }],
  };
  answers(json(body));

  expect(await read()).toEqual({ kind: 'ok', value: body });
});

test('reads the leaderboard in the order of the answer', async () => {
  const entries = [
    ENTRY,
    { ...ENTRY, versionId: 'b', origin: 'PLAYER', rating: 984, history: [] },
  ];
  answers(json(entries));

  expect(await rank()).toEqual({ kind: 'ok', value: entries });
  expect(fetch).toHaveBeenCalledWith('/api/leaderboard', { signal });
});

test.each([
  ['start', 400, 'invalid', start],
  ['start', 404, 'notFound', start],
  ['start', 409, 'unavailable', start],
  ['start', 500, 'unavailable', start],
  ['read', 400, 'notFound', read],
  ['read', 404, 'notFound', read],
  ['read', 500, 'unavailable', read],
  ['rank', 400, 'unavailable', rank],
  ['rank', 404, 'unavailable', rank],
  ['rank', 500, 'unavailable', rank],
])(
  '%s takes %i as %s and keeps no error text',
  async (_, status, kind, call) => {
    answers(json({ message: RAW }, status));

    expect(await call()).toStrictEqual({ kind });
  },
);

describe.each([
  ['start', start],
  ['read', read],
  ['rank', rank],
])('%s', (_, call) => {
  test('takes a failed connection as unavailable without its text', async () => {
    fetch.mockRejectedValue(new TypeError(RAW));

    expect(await call()).toStrictEqual(UNAVAILABLE);
  });

  test('takes a body that is no JSON as unavailable', async () => {
    answers(new Response(RAW));

    expect(await call()).toStrictEqual(UNAVAILABLE);
  });
});

test.each([null, {}, { tournamentId: 1 }])(
  'takes the start body %j as unavailable',
  async (body) => {
    answers(json(body, 201));

    expect(await start()).toEqual(UNAVAILABLE);
  },
);

const withMatch = (change: object) => ({
  ...TOURNAMENT,
  matches: [MATCH, { ...MATCH, ...change }],
});

test.each([
  null,
  {},
  { matches: [] },
  { status: 'RUNNING' },
  { status: 'VOID', matches: [] },
  { status: 'RUNNING', matches: [null] },
  withMatch({ matchId: undefined }),
  withMatch({ matchId: 1 }),
  withMatch({ status: undefined }),
  withMatch({ status: 'PAUSED' }),
  withMatch({ strategyVersionIds: undefined }),
  withMatch({ strategyVersionIds: ['b'] }),
  withMatch({ strategyVersionIds: ['a', 'b', 'c'] }),
  withMatch({ strategyVersionIds: ['b', 1] }),
  withMatch({ winners: undefined }),
  withMatch({ winners: [1] }),
  withMatch({ winners: ['c'] }),
  withMatch({ winners: ['a', 'c'] }),
])('takes the tournament body %j as unavailable', async (body) => {
  answers(json(body));

  expect(await read()).toEqual(UNAVAILABLE);
});

const withEntry = (change: object) => [ENTRY, { ...ENTRY, ...change }];

test.each([
  null,
  {},
  [null],
  withEntry({ versionId: undefined }),
  withEntry({ name: 1 }),
  withEntry({ origin: undefined }),
  withEntry({ origin: 'GUEST' }),
  withEntry({ versionNumber: 1.5 }),
  withEntry({ versionNumber: undefined }),
  withEntry({ rating: 1.5 }),
  withEntry({ rating: '1016' }),
  withEntry({ history: undefined }),
  withEntry({ history: [null] }),
  withEntry({ history: [{ rating: 1 }] }),
  withEntry({ history: [{ tournamentId: 't1', rating: 1.5 }] }),
])('takes the leaderboard body %j as unavailable', async (body) => {
  answers(json(body));

  expect(await rank()).toEqual(UNAVAILABLE);
});
