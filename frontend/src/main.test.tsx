import { screen } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

interface Request {
  readonly method: string;
  readonly url: string;
}

type Route = (request: Request) => Response | Promise<Response>;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

const RAW =
  'io.micronaut.data.exceptions.DataAccessException: password rejected';

const api =
  (start: Response): Route =>
  ({ method, url }) => {
    if (method === 'POST') return start;
    if (url === '/api/strategies') {
      return json([{ origin: 'HOUSE', versionId: 'a', name: 'Alpha' }]);
    }
    return json({
      matchId: 'new-match',
      status: 'RUNNING',
      codeHashes: ['1'.repeat(64), '2'.repeat(64)],
    });
  };

const server = { route: api(json({})) };
const requests: Request[] = [];
const sockets: FakeSocket[] = [];

class FakeSocket {
  closed = false;

  constructor() {
    sockets.push(this);
  }

  close(): void {
    this.closed = true;
  }
}

beforeEach(() => {
  vi.resetModules();
  vi.spyOn(Math, 'random').mockReturnValue(0.5);
  server.route = api(json({ matchId: 'new-match' }, 201));
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  vi.stubGlobal('WebSocket', FakeSocket);
  vi.stubGlobal('fetch', (url: string, init: RequestInit = {}) => {
    const request = { method: init.method ?? 'GET', url };
    requests.push(request);
    return Promise.resolve(server.route(request));
  });
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.doUnmock('./App');
  vi.doUnmock('./editor/CodeEditor');
  vi.doUnmock('./editor/StrategyEditor');
  vi.restoreAllMocks();
  requests.length = 0;
  sockets.length = 0;
  document.body.replaceChildren();
  window.history.replaceState(null, '', '/');
});

/** Imports the entry point and waits until it shows the outcome that the test expects. */
async function startApplication(outcome: () => void = followsMatch) {
  document.body.innerHTML = '<div id="root"></div>';
  await act(() => import('./main'));
  await act(() => vi.waitFor(outcome));
}

function followsMatch(): void {
  expect(sockets.filter((socket) => !socket.closed)).toHaveLength(1);
}

const FAILED = 'A match could not be opened. Reload the page to try again.';

test('mounts the application in the root element', async () => {
  await startApplication();

  expect(
    screen.getByRole('heading', { name: 'Millisecond Auction' }),
  ).toBeDefined();
});

test('starts exactly one match under strict mode and follows it', async () => {
  await startApplication();

  const posts = requests.filter((request) => request.method === 'POST');
  expect(posts).toHaveLength(1);
  expect(window.location.search).toBe('?match=new-match');
});

test('shows a fixed text and no raw one when the start fails', async () => {
  server.route = api(new Response(RAW, { status: 500 }));

  await startApplication(() => screen.getByText(FAILED));

  expect(document.body.innerHTML).not.toContain('DataAccessException');
});

test('shows the editor and posts no match at ?editor', async () => {
  window.history.replaceState(null, '', '/?editor');
  // Monaco cannot draw in jsdom.
  vi.doMock('./editor/CodeEditor', () => ({ CodeEditor: () => null }));

  await startApplication(() => screen.getByText('Opening the editor.'));
  // React holds the lazy page back until an act() scope that loads it ends.
  await act(() => import('./editor/StrategyEditor'));
  await screen.findAllByRole('checkbox', { name: /Alpha/ });

  expect(screen.getByRole('button', { name: 'Save' })).toBeDefined();

  expect(requests).toEqual([{ method: 'GET', url: '/api/strategies' }]);
  expect(sockets).toEqual([]);
  expect(window.location.search).toBe('?editor');
});

test('opens the requested match although the editor is asked for too', async () => {
  window.history.replaceState(null, '', '/?editor&match=abc');

  await startApplication();

  expect(requests.filter((request) => request.method === 'POST')).toEqual([]);
  expect(requests.map((request) => request.url)).toContain('/api/matches/abc');
  expect(screen.queryByRole('button', { name: 'Save' })).toBeNull();
});

test.each<[string, string, string]>([
  ['?tournament=t1', 'Tournament', '/api/tournaments/t1'],
  ['?leaderboard', 'Leaderboard', '/api/leaderboard'],
])('opens no match at %s', async (search, heading, url) => {
  window.history.replaceState(null, '', `/${search}`);
  // No answer, so that the page starts no timer that would outlive the test.
  server.route = () => new Promise<Response>(() => undefined);

  await startApplication(() => screen.getByRole('heading', { name: heading }));

  expect(requests.map((request) => request.url)).toContain(url);
  expect(requests.every((request) => request.method === 'GET')).toBe(true);
  expect(sockets).toEqual([]);
  expect(window.location.search).toBe(search);
});

test('goes to the address of the tournament that the editor started', async () => {
  const assign = vi.fn();
  vi.stubGlobal('location', { href: 'http://localhost/?editor', assign });
  vi.doMock('./App', () => ({
    App: ({ onEntered }: { onEntered: (tournamentId: string) => void }) => (
      <button
        type="button"
        onClick={() => {
          onEntered('t1');
        }}
      >
        Enter
      </button>
    ),
  }));
  await startApplication(() => screen.getByRole('button', { name: 'Enter' }));

  screen.getByRole('button', { name: 'Enter' }).click();

  expect(assign).toHaveBeenCalledWith('?tournament=t1');
});

test('goes to the address of the match that the editor started', async () => {
  const assign = vi.fn();
  vi.stubGlobal('location', {
    href: 'http://localhost/?editor',
    assign,
  });
  vi.doMock('./App', () => ({
    App: ({ onStarted }: { onStarted: (matchId: string) => void }) => (
      <button
        type="button"
        onClick={() => {
          onStarted('abc');
        }}
      >
        Start
      </button>
    ),
  }));
  await startApplication(() => screen.getByRole('button', { name: 'Start' }));

  screen.getByRole('button', { name: 'Start' }).click();

  expect(assign).toHaveBeenCalledWith('?match=abc');
});

test('shows a fixed text and no raw one when the editor cannot be loaded', async () => {
  window.history.replaceState(null, '', '/?editor');
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
  vi.doMock('./editor/StrategyEditor', () => {
    throw new Error(RAW);
  });

  await startApplication(() => screen.getByText('Something went wrong.'));

  expect(document.body.innerHTML).not.toContain('password rejected');
});

test('shows a fallback when the application fails to render', async () => {
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
  vi.doMock('./App', () => ({
    App: () => {
      throw new Error('render failure');
    },
  }));

  await startApplication(() => screen.getByText('Something went wrong.'));
});

test('fails when the page has no root element', async () => {
  await expect(import('./main')).rejects.toThrow(
    'index.html has no #root element',
  );
});
