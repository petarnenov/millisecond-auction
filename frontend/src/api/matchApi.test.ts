import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import { readEvents, readStatus, startMatch } from './matchApi';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });
const fetch = vi.fn<(url: string, init: RequestInit) => Promise<Response>>();
const { signal } = new AbortController();
const NEW_MATCH = {
  strategyVersionIds: ['a', 'b'],
  seed: 7,
  thinkingFee: { credits: 0, instructions: 1 },
};

const CODE_HASHES = ['0123456789abcdef'.repeat(4), 'f'.repeat(64)];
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
  ['start', () => startMatch(NEW_MATCH)],
] as const;

test.each([
  ['status', 400, 'notFound', () => readStatus('m', signal)],
  ['status', 404, 'notFound', () => readStatus('m', signal)],
  ['events', 400, 'notFound', () => readEvents('m', 1, signal)],
  ['events', 404, 'notFound', () => readEvents('m', 1, signal)],
  ['start', 400, 'invalid', () => startMatch(NEW_MATCH)],
  ['start', 404, 'notFound', () => startMatch(NEW_MATCH)],
])('%s takes %i as %s', async (_, status, kind, call) => {
  answers(json({ message: 'raw' }, status));

  expect(await call()).toEqual({ kind });
});

describe.each(OPERATIONS)('%s', (_, call) => {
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
  const report = {
    matchId: 'm',
    status: 'FINISHED',
    codeHashes: CODE_HASHES,
  };
  answers(json(report));

  const answer = await readStatus('a/b?c', signal);

  expect(answer).toEqual({
    kind: 'ok',
    value: report,
  });
  expect(fetch).toHaveBeenCalledWith('/api/matches/a%2Fb%3Fc', { signal });
});

test.each([
  null,
  'text',
  {},
  { matchId: 'm' },
  { status: 'RUNNING', codeHashes: CODE_HASHES },
  { matchId: 'm', status: 'PAUSED', codeHashes: CODE_HASHES },
  { matchId: 1, status: 'RUNNING', codeHashes: CODE_HASHES },
  { matchId: 'm', status: 'RUNNING' },
  { matchId: 'm', status: 'RUNNING', codeHashes: 'f'.repeat(64) },
  { matchId: 'm', status: 'RUNNING', codeHashes: ['f'.repeat(63)] },
  { matchId: 'm', status: 'RUNNING', codeHashes: ['f'.repeat(65)] },
  { matchId: 'm', status: 'RUNNING', codeHashes: ['F'.repeat(64)] },
  { matchId: 'm', status: 'RUNNING', codeHashes: ['g'.repeat(64)] },
  { matchId: 'm', status: 'RUNNING', codeHashes: ['f'.repeat(64), null] },
])('takes the status body %j as unavailable', async (body) => {
  answers(json(body));

  expect(await readStatus('m', signal)).toEqual(UNAVAILABLE);
});

test.each([
  ['status', () => readStatus('m', signal)],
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
