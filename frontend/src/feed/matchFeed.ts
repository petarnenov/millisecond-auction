import { readEvents, readStatus, type MatchReport } from '../api/matchApi';
import { openMatchSocket, type SocketEnd } from '../api/matchSocket';
import { parseEvent } from '../match/matchEvent';
import { UnfitEventError } from '../match/scene';
import { appendEvent, emptyTimeline, type Timeline } from '../match/timeline';

export type FeedState =
  | 'connecting'
  | 'live'
  | 'lost'
  | 'complete'
  | 'void'
  | 'notFound'
  | 'unreadable';

export interface FeedSnapshot {
  readonly timeline: Timeline;
  readonly state: FeedState;
  /** By seat, the first seat first. Empty until the first report. */
  readonly codeHashes: readonly string[];
}

export interface MatchSources {
  readonly readStatus: typeof readStatus;
  readonly readEvents: typeof readEvents;
  readonly openSocket: typeof openMatchSocket;
}

export const FIRST_RETRY_MILLIS = 500;
export const LONGEST_RETRY_MILLIS = 5000;

const API_SOURCES: MatchSources = {
  readStatus,
  readEvents,
  openSocket: openMatchSocket,
};

const STATE_OF_END: Record<Exclude<SocketEnd, 'lost'>, FeedState> = {
  complete: 'complete',
  notFound: 'notFound',
  noResult: 'void',
};

export function initialSnapshot(): FeedSnapshot {
  return { timeline: emptyTimeline(), state: 'connecting', codeHashes: [] };
}

// A call, so that the compiler does not take an earlier check for the current value.
function isClosed(signal: AbortSignal): boolean {
  return signal.aborted;
}

/**
 * Delivers every event of a match once and in order. An aborted source is closed: whatever it
 * still reports is ignored.
 */
export class MatchFeed {
  private current = initialSnapshot();
  private nextSequence = 1;
  private retryMillis = FIRST_RETRY_MILLIS;
  private retryTimer: ReturnType<typeof setTimeout> | undefined;
  private source = new AbortController();
  private readonly listeners = new Set<() => void>();

  constructor(
    private readonly matchId: string,
    private readonly sources: MatchSources = API_SOURCES,
  ) {}

  start(): void {
    void this.connect();
  }

  dispose(): void {
    this.source.abort();
    clearTimeout(this.retryTimer);
    this.listeners.clear();
  }

  subscribe(listener: () => void): () => void {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  }

  snapshot(): FeedSnapshot {
    return this.current;
  }

  private async connect(): Promise<void> {
    this.source = new AbortController();
    const { signal } = this.source;
    const answer = await this.sources.readStatus(this.matchId, signal);
    if (signal.aborted) return;

    switch (answer.kind) {
      case 'notFound':
        this.finish('notFound');
        return;
      case 'unavailable':
        this.retry();
        return;
      case 'ok':
        // No notice of its own: whatever the source publishes next carries the hashes along.
        this.current = {
          ...this.current,
          codeHashes: answer.value.codeHashes,
        };
        await this.follow(answer.value, signal);
    }
  }

  private async follow(
    { matchId, status }: MatchReport,
    signal: AbortSignal,
  ): Promise<void> {
    switch (status) {
      case 'VOID':
        this.finish('void');
        return;
      case 'RUNNING':
        this.listen(matchId, signal);
        return;
      case 'FINISHED':
        await this.replay(matchId, signal);
    }
  }

  private listen(matchId: string, signal: AbortSignal): void {
    const whileOpen = (handle: () => void) => {
      if (!signal.aborted) handle();
    };
    const close = this.sources.openSocket(this.matchId, this.nextSequence, {
      onOpen: () => {
        whileOpen(() => {
          this.publish({ state: 'live' });
        });
      },
      onLine: (line) => {
        whileOpen(() => {
          this.accept(line, matchId);
        });
      },
      onEnd: (end) => {
        whileOpen(() => {
          if (end === 'lost') this.retry();
          else this.finish(STATE_OF_END[end]);
        });
      },
    });
    signal.addEventListener('abort', close);
  }

  private async replay(matchId: string, signal: AbortSignal): Promise<void> {
    const answer = await this.sources.readEvents(
      this.matchId,
      this.nextSequence,
      signal,
    );
    if (signal.aborted) return;
    if (answer.kind === 'notFound') {
      this.finish('notFound');
      return;
    }
    if (answer.kind === 'unavailable') {
      this.retry();
      return;
    }
    for (const line of answer.value) {
      this.accept(line, matchId);
      if (isClosed(signal)) return;
    }
    this.finish('complete');
  }

  private accept(line: string, matchId: string): void {
    const event = parseEvent(line, matchId);
    if (!event) {
      this.finish('unreadable');
      return;
    }
    if (event.sequence < this.nextSequence) return;
    if (event.sequence > this.nextSequence) {
      this.retry();
      return;
    }
    try {
      const timeline = appendEvent(this.current.timeline, event);
      this.nextSequence += 1;
      this.retryMillis = FIRST_RETRY_MILLIS;
      this.publish({ timeline });
    } catch (error) {
      if (!(error instanceof UnfitEventError)) throw error;
      this.finish('unreadable');
    }
  }

  private retry(): void {
    this.source.abort();
    this.retryTimer = setTimeout(() => {
      void this.connect();
    }, this.retryMillis);
    this.retryMillis = Math.min(this.retryMillis * 2, LONGEST_RETRY_MILLIS);
    this.publish({ state: 'lost' });
  }

  private finish(state: FeedState): void {
    this.source.abort();
    this.publish({ state });
  }

  private publish(change: Partial<FeedSnapshot>): void {
    this.current = { ...this.current, ...change };
    this.listeners.forEach((listener) => {
      listener();
    });
  }
}
