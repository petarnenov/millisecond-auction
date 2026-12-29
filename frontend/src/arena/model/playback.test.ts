import { describe, expect, test } from 'vitest';
import { emptyScene, type RoundRecord } from '../../match/scene';
import {
  advancePlayhead,
  closedRoundCount,
  MAX_FRAME_SECONDS,
  playheadLimit,
  ROUND_SECONDS,
  shownRoundIndex,
  standingAt,
} from './playback';
import {
  discardWindow,
  initialQuality,
  recordFrame,
  type QualityState,
} from './quality';

const record = (
  round: number,
  credits: number,
  bankruptcies: readonly number[] = [],
): RoundRecord => ({
  round,
  clearingPrice: null,
  bids: [],
  failures: [],
  fees: [],
  bankruptcies,
  credits: [credits],
});

const ROUNDS = [record(1, 90), record(2, 0, [1]), record(3, 0)];

describe('the playhead', () => {
  test.each<[string, number, number[] | null, number]>([
    ['the newest round of a running match', 3, null, 2],
    ['every round of an ended match', 3, [1], 3],
    ['nothing before the first round', 0, null, 0],
  ])('may play %s', (_, count, winners, closed) => {
    const scene = {
      ...emptyScene(),
      rounds: ROUNDS.slice(0, count),
      winners,
    };

    expect(closedRoundCount(scene)).toBe(closed);
  });

  test('waits at the end of the last closed round and continues with the next', () => {
    const waiting = advancePlayhead(0.95, 0.1, playheadLimit(2, false));

    expect(waiting).toBe(2 * ROUND_SECONDS);
    expect(advancePlayhead(waiting, 0.1, playheadLimit(2, false))).toBe(
      waiting,
    );
    expect(advancePlayhead(waiting, 0.1, playheadLimit(3, false))).toBeCloseTo(
      1.1,
    );
  });

  test('runs on after the end of the match', () => {
    expect(advancePlayhead(10, 0.1, playheadLimit(2, true))).toBeCloseTo(10.1);
  });

  test('moves by one step only in a very long frame', () => {
    expect(advancePlayhead(1, 60, Number.POSITIVE_INFINITY)).toBe(
      1 + MAX_FRAME_SECONDS,
    );
  });

  test('never moves back', () => {
    expect(advancePlayhead(2, -1, 5)).toBe(2);
    expect(advancePlayhead(2, 0.1, 1)).toBe(2);
  });

  test.each<[number, number, number | undefined]>([
    [0, 0, undefined],
    [0, 3, 0],
    [0.5, 3, 1],
    [100, 3, 2],
  ])(
    'at %s s of %i closed rounds shows round index %s',
    (time, closed, index) => {
      expect(shownRoundIndex(time, closed)).toBe(index);
    },
  );

  test.each<[number | undefined, number, boolean]>([
    [undefined, 100, false],
    [0, 90, false],
    [1, 0, true],
    [2, 0, true],
  ])(
    'labels the shown round index %s with %i credits',
    (shown, credits, bankrupt) => {
      const seat = { seat: 1, startingCredits: 100 };

      expect(standingAt(ROUNDS, shown, seat)).toEqual({ credits, bankrupt });
    },
  );
});

describe('quality', () => {
  /** Frames of one rate, for so many whole seconds. */
  const played = (
    state: QualityState,
    framesPerSecond: number,
    seconds: number,
  ) =>
    Array.from({ length: framesPerSecond * seconds }).reduce<QualityState>(
      (each) => recordFrame(each, 1 / framesPerSecond + 1e-9),
      state,
    );

  test.each<[string, number, number, string]>([
    ['stays full at a good frame rate', 60, 10, 'full'],
    ['stays full after one bad second', 40, 1, 'full'],
    ['drops after two bad seconds', 40, 2, 'reduced'],
    ['does not drop again after one more bad second', 40, 3, 'reduced'],
    ['drops again after two more', 40, 4, 'low'],
    ['does not drop below low', 40, 10, 'low'],
  ])('%s', (_, framesPerSecond, seconds, level) => {
    expect(played(initialQuality(), framesPerSecond, seconds).level).toBe(
      level,
    );
  });

  test('forgets a bad second that a good one follows', () => {
    const state = played(played(initialQuality(), 40, 1), 60, 1);

    expect(played(state, 40, 1).level).toBe('full');
  });

  test('does not rise again', () => {
    const lowered = played(initialQuality(), 40, 2);

    expect(played(lowered, 60, 10).level).toBe('reduced');
  });

  test('counts slow frames, however slow', () => {
    const state = [3, 3].reduce(recordFrame, initialQuality());

    expect(state.level).toBe('reduced');
  });

  test('drops the window of a hidden page but keeps what it counted before', () => {
    const before = played(initialQuality(), 40, 1);

    const hidden = discardWindow(recordFrame(before, 0.5));

    expect(hidden).toEqual(before);
  });
});
