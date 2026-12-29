import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import {
  listHouseVersionIds,
  readEvents,
  readStatus,
  startMatch,
} from './matchApi';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });
const fetch = vi.fn<(url: string, init: RequestInit) => Promise<Response>>();
const { signal } = new AbortController();
const NEW_MATCH = {
  strategyVersionIds: ['a', 'b'],
  seed: 7,
  thinkingFee: { credits: 0, instructions: 1 },
};

const answers = (response: Response) => fetch.mockResolvedValue(response);
const UNAVAILABLE = { kind: 'unavailable' };

beforeEach(() => {
  vi.stubGlobal('fetch', fetch);
});

afterEach(() => {
  vi.unstubAllGlobals();
  fetch.mockReset();
});

const OPERATIONS = [
  ['status', () => readStatus('m', signal)],
  ['events', () => readEvents('m', 1, signal)],
  ['strategies', () => listHouseVersionIds()],
  ['start', () => startMatch(NEW_MATCH)],
] as const;

describe.each(OPERATIONS)('%s', (_, call) => {
  test.each([400, 404])('takes %i as not found', async (status) => {
    answers(json({ message: 'raw' }, status));

    expect(await call()).toEqual({ kind: 'notFound' });
  });

  test.each([409, 500, 503])('takes %i as unavailable', async (status) => {
    answers(json({ message: 'raw' }, status));

    expect(await call()).toEqual(UNAVAILABLE);
  });

  test('takes a failed connection as unavailable', async () => {
    fetch.mockRejectedValue(new TypeError('fetch failed'));

    expect(await call()).toEqual(UNAVAILABLE);
  });
});

test('reads the status at the encoded address of the match', async () => {
  answers(json({ matchId: 'm', status: 'FINISHED' }));

  const answer = await readStatus('a/b?c', signal);

  expect(answer).toEqual({
    kind: 'ok',
    value: { matchId: 'm', status: 'FINISHED' },
  });
  expect(fetch).toHaveBeenCalledWith('/api/matches/a%2Fb%3Fc', { signal });
});

test.each([
  null,
  'text',
  {},
  { matchId: 'm' },
  { status: 'RUNNING' },
  { matchId: 'm', status: 'PAUSED' },
  { matchId: 1, status: 'RUNNING' },
])('takes the status body %j as unavailable', async (body) => {
  answers(json(body));

  expect(await readStatus('m', signal)).toEqual(UNAVAILABLE);
});

test.each([
  ['status', () => readStatus('m', signal)],
  ['strategies', () => listHouseVersionIds()],
  ['start', () => startMatch(NEW_MATCH)],
])('takes a broken %s body as unavailable', async (_, call) => {
  answers(new Response('<html>', { status: 200 }));

  expect(await call()).toEqual(UNAVAILABLE);
});

test('reads the event lines from a sequence number', async () => {
  answers(new Response('{"a":1}\n{"a":2}\n'));

  const answer = await readEvents('a b', 42, signal);

  expect(answer).toEqual({ kind: 'ok', value: ['{"a":1}', '{"a":2}'] });
  expect(fetch).toHaveBeenCalledWith('/api/matches/a%20b/events?from=42', {
    signal,
  });
});

test('reads an empty event log as no lines', async () => {
  answers(new Response(''));

  expect(await readEvents('m', 9, signal)).toEqual({ kind: 'ok', value: [] });
});

test('lists the versions of the house strategies only', async () => {
  answers(
    json([
      { origin: 'HOUSE', versionId: 'a' },
      { origin: 'USER', versionId: 'b' },
      { origin: 'HOUSE', versionId: 'c' },
    ]),
  );

  expect(await listHouseVersionIds()).toEqual({
    kind: 'ok',
    value: ['a', 'c'],
  });
  expect(fetch).toHaveBeenCalledWith('/api/strategies', {});
});

test.each([{}, [{ origin: 'HOUSE' }], [{ versionId: 'a' }], [null]])(
  'takes the strategy list %j as unavailable',
  async (body) => {
    answers(json(body));

    expect(await listHouseVersionIds()).toEqual(UNAVAILABLE);
  },
);

test('posts the new match and answers with its ID', async () => {
  answers(json({ matchId: 'm' }, 201));

  const answer = await startMatch(NEW_MATCH);

  expect(answer).toEqual({ kind: 'ok', value: 'm' });
  expect(fetch).toHaveBeenCalledWith('/api/matches', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: '{"strategyVersionIds":["a","b"],"seed":7,"thinkingFee":{"credits":0,"instructions":1}}',
  });
});

test('takes a start answer without an ID as unavailable', async () => {
  answers(json({}, 201));

  expect(await startMatch(NEW_MATCH)).toEqual(UNAVAILABLE);
});
