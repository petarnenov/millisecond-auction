import { screen } from '@testing-library/react';
import { act } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

interface Request {
  readonly method: string;
  readonly url: string;
}

type Route = (request: Request) => Response;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });

const RAW =
  'io.micronaut.data.exceptions.DataAccessException: password rejected';

const api =
  (start: Response): Route =>
  ({ method, url }) => {
    if (method === 'POST') return start;
    if (url === '/api/strategies') {
      return json([{ origin: 'HOUSE', versionId: 'a' }]);
    }
    return json({ matchId: 'new-match', status: 'RUNNING' });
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
