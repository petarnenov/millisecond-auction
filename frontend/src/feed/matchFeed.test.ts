import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import type { Answer, MatchReport, MatchStatus } from '../api/matchApi';
import type { SocketListener } from '../api/matchSocket';
import { parseEvent, type MatchEvent } from '../match/matchEvent';
import { applyEvent, emptyScene } from '../match/scene';
import { appendEvent, emptyTimeline } from '../match/timeline';
import { MatchFeed, type MatchSources } from './matchFeed';

const MATCH_ID = '00000000-0000-0000-0000-000000000001';

const job = { round: 1, job: 1 };
const started = {
  type: 'MATCH_STARTED',
  round: 0,
  engineVersion: 1,
  bots: 2,
  cores: 4,
  rounds: 2,
  virtualMillisPerSlice: 10,
  startingCredits: 100,
  reservePrice: 1,
};

const LINES = [
  started,
  { type: 'JOB_ARRIVED', ...job, size: 2, deadline: 8, reward: 20 },
  { type: 'BID_SUBMITTED', ...job, bot: 1, price: 9 },
  { type: 'BID_SUBMITTED', ...job, bot: 2, price: 3 },
  { type: 'CLEARING_PRICE_SET', round: 1, price: 3 },
  { type: 'BID_WON', ...job, bot: 1, price: 9, paid: 3 },
  { type: 'BID_LOST', ...job, bot: 2, price: 3 },
  { type: 'THINKING_FEE_CHARGED', round: 1, bot: 2, fee: 5 },
  { type: 'CLEARING_PRICE_SET', round: 2, price: 1 },
  { type: 'MATCH_ENDED', round: 2, winners: [1] },
].map((body, index) =>
  JSON.stringify({ match: MATCH_ID, sequence: index + 1, ...body }),
);

const eventsOf = (lines: readonly string[]) =>
  lines.map((line) => parseEvent(line, MATCH_ID) as MatchEvent);

function timelineOf(lines: readonly string[]) {
  return eventsOf(lines).reduce(appendEvent, emptyTimeline());
}

/** Without the timeline: the plain reducer over the events up to a round, by their round field. */
function sceneAfterRound(round: number) {
  return eventsOf(LINES)
    .filter((event) => event.round <= round)
    .reduce(applyEvent, emptyScene());
}

const TIMELINE = timelineOf(LINES);
const ENTRIES = [0, 1, 2].map(sceneAfterRound);
const CODE_HASHES = ['1'.repeat(64), '2'.repeat(64)];

const report = (status: MatchStatus): Answer<MatchReport> => ({
  kind: 'ok',
  value: { matchId: MATCH_ID, status, codeHashes: CODE_HASHES },
});

const log = (lines: readonly string[]): Answer<readonly string[]> => ({
  kind: 'ok',
  value: lines,
});

interface OpenedSocket {
  readonly from: number;
  readonly listener: SocketListener;
  closed: boolean;
}

function fakeSources() {
  const sockets: OpenedSocket[] = [];
  const readStatus = vi.fn<MatchSources['readStatus']>(() =>
    Promise.resolve(report('RUNNING')),
  );
  const readEvents = vi.fn<MatchSources['readEvents']>(() =>
    Promise.resolve(log([])),
  );
  const openSocket: MatchSources['openSocket'] = (_, from, listener) => {
    const opened = { from, listener, closed: false };
    sockets.push(opened);
    return () => {
      opened.closed = true;
    };
  };
  const socket = (): OpenedSocket => {
    const latest = sockets.at(-1);
    if (!latest) throw new Error('no socket was opened');
    return latest;
  };
  const send = (lines: readonly string[]) => {
    const { listener } = socket();
    lines.forEach((line) => {
      listener.onLine(line);
    });
  };

  return { readStatus, readEvents, openSocket, sockets, socket, send };
}

const UNAVAILABLE = { kind: 'unavailable' } as const;
const NOT_FOUND = { kind: 'notFound' } as const;

let sources: ReturnType<typeof fakeSources>;
let feed: MatchFeed;

const flush = () => vi.advanceTimersByTimeAsync(0);
const wait = (millis: number) => vi.advanceTimersByTimeAsync(millis);
const state = () => feed.snapshot().state;
const sequences = () => sources.sockets.map((socket) => socket.from);

async function start() {
  feed.start();
  await flush();
}

beforeEach(() => {
  vi.useFakeTimers();
  sources = fakeSources();
  feed = new MatchFeed(MATCH_ID, sources);
});

afterEach(() => {
  feed.dispose();
  vi.useRealTimers();
});

describe('choice of the source', () => {
  test('starts connecting with an empty scene', () => {
    expect(feed.snapshot()).toEqual({
      timeline: emptyTimeline(),
      state: 'connecting',
      codeHashes: [],
    });
  });

  test('gives the code hashes of the report with what the source publishes next', async () => {
    await start();
    sources.socket().listener.onOpen();

    expect(feed.snapshot().codeHashes).toEqual(CODE_HASHES);
  });

  test('a running match comes from the socket, from the first event', async () => {
    await start();
    sources.socket().listener.onOpen();

    expect(sequences()).toEqual([1]);
    expect(state()).toBe('live');
    expect(sources.readEvents).not.toHaveBeenCalled();
  });

  test('a finished match comes from the events read', async () => {
    sources.readStatus.mockResolvedValue(report('FINISHED'));
    sources.readEvents.mockResolvedValue(log(LINES));

    await start();

    expect(feed.snapshot()).toEqual({
      timeline: TIMELINE,
      state: 'complete',
      codeHashes: CODE_HASHES,
    });
    expect(sources.readEvents.mock.calls[0]?.[1]).toBe(1);
    expect(sources.sockets).toEqual([]);
  });

  test('a void match has no result and reads no events', async () => {
    sources.readStatus.mockResolvedValue(report('VOID'));

    await start();

    expect(state()).toBe('void');
    expect(sources.sockets).toEqual([]);
    expect(sources.readEvents).not.toHaveBeenCalled();
    expect(vi.getTimerCount()).toBe(0);
  });

  test('an unknown match is not asked for again', async () => {
    sources.readStatus.mockResolvedValue(NOT_FOUND);

    await start();

    expect(state()).toBe('notFound');
    expect(vi.getTimerCount()).toBe(0);
  });

  test('an unknown event log ends the feed as not found', async () => {
    sources.readStatus.mockResolvedValue(report('FINISHED'));
    sources.readEvents.mockResolvedValue(NOT_FOUND);

    await start();

    expect(state()).toBe('notFound');
    expect(vi.getTimerCount()).toBe(0);
  });

  test('an unavailable status is read again', async () => {
    sources.readStatus.mockResolvedValueOnce(UNAVAILABLE);

    await start();
    expect(state()).toBe('lost');
    await wait(500);

    expect(sources.readStatus).toHaveBeenCalledTimes(2);
    expect(sequences()).toEqual([1]);
  });

  test('an unavailable events read is retried after a new status read', async () => {
    sources.readStatus.mockResolvedValue(report('FINISHED'));
    sources.readEvents.mockResolvedValueOnce(UNAVAILABLE);
    sources.readEvents.mockResolvedValueOnce(log(LINES));

    await start();
    expect(state()).toBe('lost');
    await wait(500);

    expect(sources.readStatus).toHaveBeenCalledTimes(2);
    expect(feed.snapshot()).toEqual({
      timeline: TIMELINE,
      state: 'complete',
      codeHashes: CODE_HASHES,
    });
  });

  test('parses the lines with the match ID of the status answer', async () => {
    feed = new MatchFeed('ABC', sources);

    await start();
    sources.send(LINES);

    expect(feed.snapshot().timeline).toEqual(TIMELINE);
  });
});

test('the socket and the events read give the same timeline, and each entry is the scene after that round', async () => {
  await start();
  sources.send(LINES);
  const live = feed.snapshot().timeline;
  const replayed = new MatchFeed(MATCH_ID, sources);
  sources.readStatus.mockResolvedValue(report('FINISHED'));
  sources.readEvents.mockResolvedValue(log(LINES));
  replayed.start();
  await flush();

  expect(replayed.snapshot().timeline).toEqual(live);
  expect(live.closed).toEqual(ENTRIES);
  expect(live.closed.at(-1)?.winners).toEqual([1]);
});

test('a reconnect in the middle of a round leaves the same entries', async () => {
  await start();
  sources.send(LINES.slice(0, 6));
  const beforeTheDrop = feed.snapshot().timeline.closed;
  sources.socket().listener.onEnd('lost');
  await wait(500);

  sources.send(LINES);

  expect(beforeTheDrop).toEqual(ENTRIES.slice(0, 1));
  expect(feed.snapshot().timeline.closed[0]).toBe(beforeTheDrop[0]);
  expect(feed.snapshot().timeline.closed).toEqual(ENTRIES);
});

test('tells its listeners each change until they leave', async () => {
  const listener = vi.fn();
  const leave = feed.subscribe(listener);
  await start();

  sources.send(LINES.slice(0, 2));
  leave();
  sources.send(LINES.slice(2, 3));

  expect(listener).toHaveBeenCalledTimes(2);
});

describe('resume', () => {
  test('a drop in the middle resumes at the first missing number', async () => {
    await start();
    sources.send(LINES.slice(0, 6));

    sources.socket().listener.onEnd('lost');
    expect(state()).toBe('lost');
    expect(feed.snapshot().timeline).toEqual(timelineOf(LINES.slice(0, 6)));
    await wait(500);
    sources.socket().listener.onOpen();
    sources.send(LINES.slice(6));
    sources.socket().listener.onEnd('complete');

    expect(sequences()).toEqual([1, 7]);
    expect(feed.snapshot()).toEqual({
      timeline: TIMELINE,
      state: 'complete',
      codeHashes: CODE_HASHES,
    });
  });

  test('drops events that were already applied', async () => {
    await start();

    sources.send(LINES.slice(0, 6));
    sources.send(LINES);

    expect(feed.snapshot().timeline).toEqual(TIMELINE);
    expect(sources.socket().closed).toBe(false);
  });

  test('a gap closes the source and asks from the missing number', async () => {
    await start();
    sources.send(LINES.slice(0, 3));

    sources.send(LINES.slice(5, 7));

    expect(sources.socket().closed).toBe(true);
    expect(state()).toBe('lost');
    expect(feed.snapshot().timeline).toEqual(timelineOf(LINES.slice(0, 3)));
    await wait(500);
    sources.send(LINES.slice(3));
    expect(sequences()).toEqual([1, 4]);
    expect(feed.snapshot().timeline).toEqual(TIMELINE);
    expect(vi.getTimerCount()).toBe(0);
  });

  test('a match that finished during the drop is completed from the events read', async () => {
    await start();
    sources.send(LINES.slice(0, 6));
    sources.readStatus.mockResolvedValue(report('FINISHED'));
    sources.readEvents.mockResolvedValue(log(LINES.slice(6)));

    sources.socket().listener.onEnd('lost');
    await wait(500);

    expect(sources.readEvents.mock.calls[0]?.[1]).toBe(7);
    expect(sources.sockets).toHaveLength(1);
    expect(feed.snapshot()).toEqual({
      timeline: TIMELINE,
      state: 'complete',
      codeHashes: CODE_HASHES,
    });
  });

  test('a gap in the events read is read again and not shown', async () => {
    sources.readStatus.mockResolvedValue(report('FINISHED'));
    sources.readEvents.mockResolvedValueOnce(
      log([...LINES.slice(0, 3), ...LINES.slice(5)]),
    );
    sources.readEvents.mockResolvedValueOnce(log(LINES.slice(3)));

    await start();
    expect(state()).toBe('lost');
    await wait(500);

    expect(sources.readEvents.mock.calls[1]?.[1]).toBe(4);
    expect(feed.snapshot()).toEqual({
      timeline: TIMELINE,
      state: 'complete',
      codeHashes: CODE_HASHES,
    });
  });

  test('waits 500 ms, doubles up to 5 s and starts over after an event', async () => {
    await start();
    const dropAndWait = async (millis: number) => {
      const opened = sources.sockets.length;
      sources.socket().listener.onEnd('lost');
      await wait(millis - 1);
      expect(sources.sockets).toHaveLength(opened);
      await wait(1);
      expect(sources.sockets).toHaveLength(opened + 1);
    };

    for (const millis of [500, 1000, 2000, 4000, 5000, 5000]) {
      await dropAndWait(millis);
    }
    sources.send(LINES.slice(0, 1));
    await dropAndWait(500);
  });

  test('a repeated event does not start the backoff over', async () => {
    await start();
    sources.send(LINES.slice(0, 1));
    sources.socket().listener.onEnd('lost');
    await wait(500);

    sources.send(LINES.slice(0, 1));
    sources.socket().listener.onEnd('lost');
    await wait(999);

    expect(sources.sockets).toHaveLength(2);
  });
});

describe('closed sources', () => {
  test.each(['complete', 'lost', 'notFound', 'noResult'] as const)(
    'a late %s end after a gap changes nothing',
    async (end) => {
      await start();
      sources.send(LINES.slice(1, 2));
      const closed = sources.socket();

      closed.listener.onEnd(end);
      closed.listener.onOpen();
      closed.listener.onLine(LINES[0] ?? '');

      expect(feed.snapshot()).toEqual({
        timeline: emptyTimeline(),
        state: 'lost',
        codeHashes: CODE_HASHES,
      });
      expect(vi.getTimerCount()).toBe(1);
    },
  );

  test.each([
    ['complete', 'complete'],
    ['notFound', 'notFound'],
    ['noResult', 'void'],
  ] as const)('the end %s is final as %s', async (end, expected) => {
    await start();

    sources.socket().listener.onEnd(end);
    sources.socket().listener.onEnd('lost');

    expect(state()).toBe(expected);
    expect(sources.socket().closed).toBe(true);
    expect(vi.getTimerCount()).toBe(0);
  });

  test('dispose closes the socket and ignores what still arrives', async () => {
    const listener = vi.fn();
    feed.subscribe(listener);
    await start();

    feed.dispose();
    sources.send(LINES);
    sources.socket().listener.onEnd('lost');

    expect(sources.socket().closed).toBe(true);
    expect(feed.snapshot().timeline).toEqual(emptyTimeline());
    expect(listener).not.toHaveBeenCalled();
    expect(vi.getTimerCount()).toBe(0);
  });

  test('dispose cancels the waiting retry', async () => {
    await start();
    sources.socket().listener.onEnd('lost');

    feed.dispose();

    expect(vi.getTimerCount()).toBe(0);
  });

  test.each([report('RUNNING'), UNAVAILABLE, NOT_FOUND])(
    'a status answer after dispose is ignored: %j',
    async (answer) => {
      sources.readStatus.mockResolvedValue(answer);
      feed.start();
      feed.dispose();
      await flush();

      expect(sources.readStatus.mock.calls[0]?.[1].aborted).toBe(true);
      expect(sources.sockets).toEqual([]);
      expect(state()).toBe('connecting');
      expect(vi.getTimerCount()).toBe(0);
    },
  );

  test.each([log(LINES), UNAVAILABLE, NOT_FOUND])(
    'an events answer after dispose is ignored: %j',
    async (answer) => {
      let resolve: (value: typeof answer) => void = () => undefined;
      const promise = new Promise<typeof answer>((settle) => {
        resolve = settle;
      });
      sources.readStatus.mockResolvedValue(report('FINISHED'));
      sources.readEvents.mockReturnValue(promise);
      await start();

      feed.dispose();
      resolve(answer);
      await flush();

      expect(sources.readEvents.mock.calls[0]?.[2].aborted).toBe(true);
      expect(feed.snapshot()).toEqual({
        timeline: emptyTimeline(),
        state: 'connecting',
        codeHashes: CODE_HASHES,
      });
      expect(vi.getTimerCount()).toBe(0);
    },
  );
});

describe('unreadable events', () => {
  const [first = ''] = LINES;
  const misfit = JSON.stringify({ match: MATCH_ID, sequence: 2, ...started });

  test.each([
    ['a line that is no event', 'not json'],
    ['an event of another match', first.replace(MATCH_ID, 'another')],
    ['an event that does not fit', misfit],
  ])('%s ends the live feed without a reconnect', async (_, line) => {
    await start();

    sources.send([first, line, ...LINES.slice(1)]);
    sources.socket().listener.onEnd('lost');

    expect(state()).toBe('unreadable');
    expect(sources.socket().closed).toBe(true);
    expect(feed.snapshot().timeline).toEqual(timelineOf([first]));
    expect(vi.getTimerCount()).toBe(0);
  });

  test('a bad line of the events read ends the feed there', async () => {
    sources.readStatus.mockResolvedValue(report('FINISHED'));
    sources.readEvents.mockResolvedValue(log([first, 'not json']));

    await start();

    expect(state()).toBe('unreadable');
    expect(vi.getTimerCount()).toBe(0);
  });

  test('a failure other than a misfit is not hidden', async () => {
    await start();
    feed.subscribe(() => {
      throw new TypeError('listener failure');
    });

    expect(() => {
      sources.send([first]);
    }).toThrow(TypeError);
  });
});
