import { describe, expect, test } from 'vitest';
import {
  discardWindow,
  initialQuality,
  recordFrame,
  type QualityState,
} from './quality';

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
