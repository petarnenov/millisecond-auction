import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { openMatchSocket } from './matchSocket';

class FakeSocket {
  onopen: (() => void) | null = null;
  onmessage: ((message: { data: unknown }) => void) | null = null;
  onclose: ((end: { code: number; reason: string }) => void) | null = null;
  closed = false;

  constructor(readonly url: string) {}

  close(): void {
    this.closed = true;
  }
}

const listener = { onOpen: vi.fn(), onLine: vi.fn(), onEnd: vi.fn() };
const sockets: FakeSocket[] = [];

const socket = (): FakeSocket => {
  const latest = sockets.at(-1);
  if (!latest) throw new Error('no socket was opened');
  return latest;
};

beforeEach(() => {
  vi.stubGlobal(
    'WebSocket',
    class extends FakeSocket {
      constructor(url: string) {
        super(url);
        sockets.push(this);
      }
    },
  );
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.resetAllMocks();
  sockets.length = 0;
});

test('connects to the encoded address of the match from a sequence number', () => {
  openMatchSocket('a/b c', 12, listener);

  expect(socket().url).toBe(
    `ws://${window.location.host}/ws/matches/a%2Fb%20c?from=12`,
  );
});

test('uses the secure scheme on a secure page', () => {
  vi.stubGlobal('window', {
    location: { protocol: 'https:', host: 'arena.example' },
  });

  openMatchSocket('m', 1, listener);

  expect(socket().url).toBe('wss://arena.example/ws/matches/m?from=1');
});

test('hands on the opening and each text message', () => {
  openMatchSocket('m', 1, listener);

  socket().onopen?.();
  socket().onmessage?.({ data: 'line' });

  expect(listener.onOpen).toHaveBeenCalledOnce();
  expect(listener.onLine).toHaveBeenCalledWith('line');
});

test('hands on a binary message as an empty line', () => {
  openMatchSocket('m', 1, listener);

  socket().onmessage?.({ data: new ArrayBuffer(1) });

  expect(listener.onLine).toHaveBeenCalledWith('');
});

test.each([
  [1000, 'complete'],
  [4400, 'notFound'],
  [4404, 'notFound'],
  [4409, 'noResult'],
  [1001, 'lost'],
  [1006, 'lost'],
  [1009, 'lost'],
  [1011, 'lost'],
  [1013, 'lost'],
  [4000, 'lost'],
])('reads the close code %i as %s, without the reason', (code, end) => {
  openMatchSocket('m', 1, listener);

  socket().onclose?.({ code, reason: 'raw reason' });

  expect(listener.onEnd.mock.calls).toEqual([[end]]);
});

test('closes the connection with the returned function', () => {
  const close = openMatchSocket('m', 1, listener);

  close();

  expect(socket().closed).toBe(true);
});
