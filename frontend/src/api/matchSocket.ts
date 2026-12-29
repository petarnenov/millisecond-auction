export type SocketEnd = 'complete' | 'notFound' | 'noResult' | 'lost';

export interface SocketListener {
  onOpen(): void;
  onLine(line: string): void;
  onEnd(end: SocketEnd): void;
}

const ENDS: ReadonlyMap<number, SocketEnd> = new Map([
  [1000, 'complete'],
  [4400, 'notFound'],
  [4404, 'notFound'],
  [4409, 'noResult'],
]);

/** Returns the function that closes the connection. */
export function openMatchSocket(
  matchId: string,
  from: number,
  listener: SocketListener,
): () => void {
  const scheme = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  const socket = new WebSocket(
    `${scheme}//${window.location.host}/ws/matches/${encodeURIComponent(matchId)}?from=${String(from)}`,
  );
  socket.onopen = () => {
    listener.onOpen();
  };
  socket.onmessage = ({ data }: MessageEvent<unknown>) => {
    listener.onLine(typeof data === 'string' ? data : '');
  };
  socket.onclose = ({ code }) => {
    listener.onEnd(ENDS.get(code) ?? 'lost');
  };
  return () => {
    socket.close();
  };
}
