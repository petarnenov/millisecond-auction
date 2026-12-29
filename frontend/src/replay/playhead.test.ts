import { describe, expect, test } from 'vitest';
import { effectsAt, type ArenaMatch } from '../arena/model/effects';
import type { RoundRecord } from '../match/scene';
import {
  advancePlayhead,
  initialPlayhead,
  isMoving,
  MAX_FRAME_SECONDS,
  pause,
  play,
  resumeAt,
  roundAt,
  ROUND_SECONDS,
  seek,
  type Direction,
  type Limits,
  type Playhead,
} from './playhead';

const FRAMES_PER_SECOND = 60;
const CLOSED = 20;
const RUNNING: Limits = { closed: CLOSED, ended: false };
const ENDED: Limits = { closed: CLOSED, ended: true };

/** Frames of one length until so many seconds have passed. */
function advance(
  playhead: Playhead,
  seconds: number,
  limits: Limits = RUNNING,
): Playhead {
  const start = playhead.now;
  let current = playhead;
  const frames = Math.round(seconds * FRAMES_PER_SECOND);
  for (let frame = 1; frame <= frames; frame += 1) {
    const now = start + frame / FRAMES_PER_SECOND;
    current = advancePlayhead(current, now, limits);
  }
  return current;
}

/** Stands at a time, as if it had rested there for long. */
const standingAt = (time: number): Playhead => ({
  ...pause(initialPlayhead()),
  time,
  now: 100,
});

/** Where a chosen round comes to rest. */
const restOf = (round: number) => (round - 1) * ROUND_SECONDS + 0.35;

const record = (round: number): RoundRecord => ({
  round,
  clearingPrice: 1,
  bids: [{ seat: 1, job: 1, price: round, outcome: { kind: 'won', paid: 1 } }],
  failures: [],
  fees: [{ seat: 1, amount: round }],
  bankruptcies: [],
  credits: [100],
});

const MATCH: ArenaMatch = {
  rounds: Array.from({ length: CLOSED }, (_, index) => record(index + 1)),
  startingCredits: 100,
};

describe('a chosen round', () => {
  const ROUND = 8;
  const ROUTES: readonly [string, () => Playhead][] = [
    ['from just before', () => standingAt(restOf(ROUND) - 0.6)],
    ['from just behind', () => standingAt(restOf(ROUND) + 0.6)],
    ['from far before', () => standingAt(0)],
    ['from far behind', () => standingAt(9.8)],
    ['during play forward', () => advance(initialPlayhead(), 1.3)],
    [
      'during play backward',
      () => advance(play(standingAt(9), 'backward'), 0.7),
    ],
  ];

  test.each(ROUTES)('comes to rest at the same moment %s', (_, route) => {
    const arrived = advance(seek(route(), ROUND), 3);

    expect(arrived).toMatchObject({
      time: restOf(ROUND),
      mode: 'paused',
      seekRound: null,
    });
    expect(effectsAt(MATCH, arrived.time, 'full')).toEqual(
      effectsAt(MATCH, restOf(ROUND), 'full'),
    );
    expect(isMoving(arrived, RUNNING)).toBe(false);
  });

  test.each<[string, Direction]>([
    ['forward', 'forward'],
    ['backward', 'backward'],
  ])(
    'is reached first when play %s is pressed on the way, which then goes on',
    (_, direction) => {
      const onTheWay = play(seek(standingAt(0), ROUND), direction);
      let playhead = onTheWay;
      while (playhead.seekRound !== null) {
        playhead = advance(playhead, 1 / FRAMES_PER_SECOND);
      }

      expect(playhead).toMatchObject({ time: restOf(ROUND), mode: direction });
      const after = advance(playhead, 0.1).time - restOf(ROUND);
      expect(after).toBeCloseTo(direction === 'forward' ? 0.1 : -0.1);
    },
  );

  test('pauses a playback that runs', () => {
    const playhead = seek(advance(initialPlayhead(), 1), ROUND);

    expect(playhead.mode).toBe('paused');
  });

  test.each<[string, number, number]>([
    ['far ahead, to the start of the round', 0, 3.5],
    ['more than half a second before its start', 2.99, 3.5],
    ['far behind, to the end of the round after it', 9, 4.5],
    ['more than a second after its start', 4.51, 4.5],
  ])('is jumped to from %s', (_, from, landing) => {
    const moved = advancePlayhead(
      seek(standingAt(from), ROUND),
      100.01,
      RUNNING,
    );

    expect(moved.time).toBe(landing);
  });

  test.each<[string, number, number]>([
    ['half a second before its start', 3, 3.01],
    ['a second after its start', 4.5, 4.49],
  ])('is played to from %s', (_, from, next) => {
    const moved = advancePlayhead(
      seek(standingAt(from), ROUND),
      100.01,
      RUNNING,
    );

    expect(moved.time).toBeCloseTo(next);
  });

  test('is approached in reverse after a jump backwards', () => {
    const jumped = advance(seek(standingAt(9), ROUND), 1 / FRAMES_PER_SECOND);

    const later = advance(jumped, 0.3);

    expect(later.time).toBeCloseTo(jumped.time - 0.3);
  });

  test('is jumped to at most once a second', () => {
    const first = advance(seek(standingAt(0), ROUND), 0.1);

    const waiting = advance(seek(first, 18), 0.8);
    const jumped = advance(waiting, 0.2);

    expect(waiting.time).toBe(first.time);
    expect(jumped.time).toBeGreaterThan(8.4);
  });
});

test.each<[string, number]>([
  ['play forward', 3.5],
  ['play forward', 3.99],
])('%s from %s s freezes where Pause is pressed', (_, from) => {
  const frozen = pause(advance(play(standingAt(from), 'forward'), 0.005));

  const later = advance(frozen, 2);

  expect(later.time).toBe(frozen.time);
  expect(isMoving(later, RUNNING)).toBe(false);
});

test('freezes a way to a round where Pause is pressed', () => {
  const onTheWay = advance(seek(standingAt(3), 8), 0.2);

  const frozen = advance(pause(onTheWay), 2);

  expect(frozen).toMatchObject({ time: onTheWay.time, seekRound: null });
});

describe('the round shown', () => {
  test.each<[number, number, number]>([
    [0, 0, 0],
    [0, 3, 1],
    [0.5, 3, 2],
    [100, 3, 3],
  ])('at %s s of %i closed rounds is %i', (time, closed, round) => {
    expect(roundAt(time, closed)).toBe(round);
  });

  test.each<[Direction, number]>([
    ['forward', 3.5],
    ['forward', 3.85],
    ['backward', 3.99],
    ['backward', 3.6],
  ])('is round 8 while playing %s inside it, from %s s', (mode, from) => {
    const playhead = advance(play(standingAt(from), mode), 0.005);

    expect(roundAt(pause(playhead).time, CLOSED)).toBe(8);
    expect(roundAt(playhead.time, CLOSED)).toBe(8);
  });
});

describe('play', () => {
  test.each<[string, Direction, number, number]>([
    ['forward', 'forward', 0, 9],
    ['backward', 'backward', 9.5, 0.5],
  ])(
    'at two rounds a second %s never waits for the flash limit',
    (_, direction, from, to) => {
      const playhead = advance(play(standingAt(from), direction), 9);

      expect(playhead.time).toBeCloseTo(to);
    },
  );

  test('moves one step only in a very long frame', () => {
    const playhead = play(standingAt(1), 'forward');

    expect(advancePlayhead(playhead, 160, RUNNING).time).toBe(
      1 + MAX_FRAME_SECONDS,
    );
  });

  test('moves one step only in a very long frame on the way to a round', () => {
    const playhead = seek(standingAt(3.1), 8);

    expect(advancePlayhead(playhead, 160, RUNNING).time).toBe(
      3.1 + MAX_FRAME_SECONDS,
    );
  });

  test('does not move when the time of the frames goes back', () => {
    const playhead = play(standingAt(2), 'forward');

    expect(advancePlayhead(playhead, 99, RUNNING).time).toBe(2);
  });

  test('starts the time of the next frame where it is resumed', () => {
    const playhead = resumeAt(play(standingAt(2), 'forward'), 500);

    expect(advancePlayhead(playhead, 500.02, RUNNING).time).toBeCloseTo(2.02);
  });

  test('stands before a fourth decision within a second, until the second is over', () => {
    let playhead = play(standingAt(0.2), 'forward');
    // Three crossings of the decision of round 1, there and back.
    for (const mode of ['forward', 'backward', 'forward'] as const) {
      playhead = advance(play(playhead, mode), 0.1);
    }

    const held = advance(play(playhead, 'backward'), 0.5);
    const released = advance(held, 0.6);

    expect(held.time).toBeGreaterThanOrEqual(0.25);
    expect(released.time).toBeLessThan(0.25);
  });

  test('holds back a far jump until a second has passed since three crossed decisions', () => {
    // Across the decision of round 1 and back, at 100.02 s, 100.04 s and 100.06 s.
    let playhead = standingAt(0.24);
    for (const [mode, now] of [
      ['forward', 100.02],
      ['backward', 100.04],
      ['forward', 100.06],
    ] as const) {
      playhead = advancePlayhead(play(playhead, mode), now, RUNNING);
    }

    const atOnce = advancePlayhead(seek(playhead, 8), 100.08, RUNNING);
    const shortlyBefore = advancePlayhead(atOnce, 100.97, RUNNING);
    const after = advancePlayhead(shortlyBefore, 101.05, RUNNING);

    expect(atOnce.time).toBe(playhead.time);
    expect(shortlyBefore.time).toBe(playhead.time);
    expect(after.time).toBe(7 * ROUND_SECONDS);
  });
});

describe('the ends of a running match', () => {
  const end = CLOSED * ROUND_SECONDS;

  test('waits at the end of the last closed round and goes on with the next', () => {
    const waiting = advance(play(standingAt(end - 0.05), 'forward'), 1);

    const more = { closed: CLOSED + 1, ended: false };
    expect(waiting.mode).toBe('forward');
    expect(isMoving(waiting, RUNNING)).toBe(false);
    expect(roundAt(waiting.time, more.closed)).toBe(CLOSED);
    expect(isMoving(waiting, more)).toBe(true);
    expect(roundAt(advance(waiting, 0.1, more).time, more.closed)).toBe(
      CLOSED + 1,
    );
  });

  test('does not move back to a limit behind it', () => {
    const playhead = advance(play(standingAt(end), 'forward'), 1, {
      closed: 1,
      ended: false,
    });

    expect(playhead.time).toBe(end);
  });
});

describe('the ends of an ended match', () => {
  const end = CLOSED * ROUND_SECONDS + 1.5;

  test('runs 1.5 s past the last round, then presses Pause', () => {
    const playing = advance(play(standingAt(end - 0.2), 'forward'), 0.1, ENDED);

    const stopped = advance(playing, 1, ENDED);

    expect(playing.mode).toBe('forward');
    expect(stopped).toMatchObject({ time: end, mode: 'paused' });
    expect(isMoving(stopped, ENDED)).toBe(false);
  });
});

describe('a match that ends while the playhead is at the live edge', () => {
  const lastClosed = CLOSED * ROUND_SECONDS;
  const end = lastClosed + 1.5;
  const atLiveEdge = () =>
    advance(play(standingAt(lastClosed - 0.05), 'forward'), 1);

  test('plays on to the end of the match and presses Pause', () => {
    const waiting = atLiveEdge();

    const stopped = advance(waiting, 3, ENDED);

    expect(isMoving(waiting, ENDED)).toBe(true);
    expect(stopped).toMatchObject({ time: end, mode: 'paused' });
    expect(roundAt(stopped.time, ENDED.closed)).toBe(CLOSED);
  });

  test('stays on its round while paused and plays on once play is pressed', () => {
    const paused = pause(atLiveEdge());

    const held = advance(paused, 3, ENDED);
    const stopped = advance(play(held, 'forward'), 3, ENDED);

    expect(held).toMatchObject({ time: paused.time, mode: 'paused' });
    expect(isMoving(held, ENDED)).toBe(false);
    expect(roundAt(held.time, ENDED.closed)).toBe(CLOSED);
    expect(stopped).toMatchObject({ time: end, mode: 'paused' });
  });
});

test.each<[string, Limits]>([
  ['a running', RUNNING],
  ['an ended', ENDED],
])('stops at the start of %s match and presses Pause', (_, limits) => {
  const stopped = advance(play(standingAt(0.1), 'backward'), 1, limits);

  expect(stopped).toMatchObject({ time: 0, mode: 'paused' });
  expect(isMoving(stopped, limits)).toBe(false);
});
