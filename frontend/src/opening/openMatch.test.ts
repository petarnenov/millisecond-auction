import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { openMatch } from './openMatch';

interface Request {
  readonly method: string;
  readonly body: string;
}

type Route = (request: Request) => Response;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

const STRATEGIES = [
  { origin: 'PLAYER', versionId: 'u', name: 'Mine' },
  { origin: 'HOUSE', versionId: 'a', name: 'Alpha' },
  { origin: 'HOUSE', versionId: 'b', name: 'Beta' },
];

const api =
  (strategies: Response, start: Response): Route =>
  ({ method }) =>
    method === 'POST' ? start : strategies;

const working = () =>
  api(json(STRATEGIES), json({ matchId: 'new-match' }, 201));

const server = { route: working() };
const requests: Request[] = [];

beforeEach(() => {
  server.route = working();
  vi.spyOn(Math, 'random').mockReturnValue(0.5);
  vi.stubGlobal('fetch', (_: string, init: RequestInit = {}) => {
    const body = typeof init.body === 'string' ? init.body : '';
    const request = { method: init.method ?? 'GET', body };
    requests.push(request);
    return Promise.resolve(server.route(request).clone());
  });
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  requests.length = 0;
  window.history.replaceState(null, '', '/');
});

const posted = () =>
  requests
    .filter((request) => request.method === 'POST')
    .map((request) => JSON.parse(request.body) as { seed: number });

test('opens the match of the address without a request', async () => {
  window.history.replaceState(null, '', '/?match=abc');

  expect(await openMatch()).toEqual({ kind: 'opened', matchId: 'abc' });
  expect(requests).toEqual([]);
});

test.each(['/', '/?match=', '/?other=1#part'])(
  'starts a match of the house bots without fee at %s',
  async (address) => {
    window.history.replaceState(null, '', address);

    const opening = await openMatch();

    expect(opening).toEqual({ kind: 'opened', matchId: 'new-match' });
    expect(posted()).toEqual([
      {
        strategyVersionIds: ['a', 'b'],
        seed: expect.any(Number) as number,
        thinkingFee: { credits: 0, instructions: 1 },
      },
    ]);
  },
);

test('writes the new match into the address without a history entry', async () => {
  window.history.replaceState(null, '', '/?other=1#part');
  const entries = window.history.length;

  await openMatch();

  expect(window.location.search).toBe('?other=1&match=new-match');
  expect(window.location.hash).toBe('#part');
  expect(window.history.length).toBe(entries);
});

test.each([0, 0.25, 0.5, 1 - Number.EPSILON / 2])(
  'draws a safe whole seed from the random value %f',
  async (random) => {
    vi.spyOn(Math, 'random').mockReturnValue(random);

    await openMatch();

    const seed = posted()[0]?.seed;
    expect(Number.isSafeInteger(seed)).toBe(true);
  },
);

test('spans the seeds from the lowest to the highest', async () => {
  const random = vi.spyOn(Math, 'random').mockReturnValueOnce(0);
  random.mockReturnValueOnce(1 - Number.EPSILON / 2);

  await openMatch();
  window.history.replaceState(null, '', '/');
  await openMatch();

  const [lowest, highest] = posted().map((match) => match.seed);
  expect(lowest).toBe(-Number.MAX_SAFE_INTEGER);
  expect(highest).toBeGreaterThan(Number.MAX_SAFE_INTEGER - 3);
});

test.each<[string, Response, Response, number]>([
  ['the strategies cannot be read', json({}, 503), json({}), 0],
  ['the start is refused', json(STRATEGIES), json({}, 400), 1],
  ['the start is unavailable', json(STRATEGIES), json({}, 503), 1],
])('fails when %s, without a retry', async (_, strategies, start, posts) => {
  server.route = api(strategies, start);

  expect(await openMatch()).toEqual({ kind: 'failed' });
  expect(posted()).toHaveLength(posts);
  expect(window.location.search).toBe('');
});
