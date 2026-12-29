import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import { PlaybackClock } from './PlaybackClock';

const frames = new Map<number, () => void>();
let lastFrame = 0;
let millis = 0;
let clock: PlaybackClock;

/** Runs the waiting animation frames, each after so many milliseconds. */
function run(count: number, frameMillis = 50): void {
  for (let index = 0; index < count; index += 1) {
    millis += frameMillis;
    const due = [...frames.values()];
    frames.clear();
    due.forEach((callback) => {
      callback();
    });
  }
}

beforeEach(() => {
  frames.clear();
  millis = 0;
  vi.spyOn(performance, 'now').mockImplementation(() => millis);
  vi.stubGlobal('requestAnimationFrame', (callback: () => void) => {
    frames.set(++lastFrame, callback);
    return lastFrame;
  });
  vi.stubGlobal('cancelAnimationFrame', (frame: number) => {
    frames.delete(frame);
  });
  clock = new PlaybackClock();
});

afterEach(() => {
  clock.dispose();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

function started(closed: number, ended = false) {
  clock.start();
  clock.setLimits({ closed, ended });
}

describe('the frame loop', () => {
  test('asks for no frame before it is started', () => {
    clock.setLimits({ closed: 4, ended: true });

    expect(frames.size).toBe(0);
  });

  test('asks for no frame while nothing is closed', () => {
    started(0);

    expect(frames.size).toBe(0);
  });

  test('has one frame at a time, however often it is told something', () => {
    started(4);
    clock.play('forward');
    clock.setLimits({ closed: 5, ended: false });

    expect(frames.size).toBe(1);
    run(3);
    expect(frames.size).toBe(1);
  });

  test('stops when paused', () => {
    started(4);
    run(2);

    clock.pause();
    run(1);

    expect(frames.size).toBe(0);
  });

  test('stops at the last closed round and wakes for the next, without a leap', () => {
    started(1);
    run(20);
    expect(frames.size).toBe(0);
    millis += 60_000;

    clock.setLimits({ closed: 2, ended: false });
    run(1);

    expect(clock.time()).toBeCloseTo(0.55);
  });

  test('is cancelled when the clock is disposed', () => {
    started(4);

    clock.dispose();

    expect(frames.size).toBe(0);
  });

  test('runs again after a new start', () => {
    started(4);
    clock.dispose();

    clock.start();
    run(2);

    expect(clock.time()).toBeCloseTo(0.1);
  });
});

describe('listeners', () => {
  test('hear of a new round, not of every frame', () => {
    const listener = vi.fn();
    started(4);
    clock.subscribe(listener);

    run(9);
    expect(listener).not.toHaveBeenCalled();
    run(2);

    expect(listener).toHaveBeenCalledTimes(1);
    expect(clock.position(4)).toMatchObject({ round: 2, shownRound: 2 });
  });

  test('hear of a change of the mode, once', () => {
    const listener = vi.fn();
    started(4);
    clock.subscribe(listener);

    clock.pause();
    clock.pause();

    expect(listener).toHaveBeenCalledTimes(1);
  });

  test.each<[string, (leave: () => void) => void]>([
    [
      'they leave',
      (leave) => {
        leave();
      },
    ],
    [
      'the clock is disposed',
      () => {
        clock.dispose();
      },
    ],
  ])('hear nothing after %s', (_, end) => {
    const listener = vi.fn();
    started(4);

    end(clock.subscribe(listener));
    clock.pause();

    expect(listener).not.toHaveBeenCalled();
  });
});

describe('the position', () => {
  test('is the same object while nothing of it changes', () => {
    started(4);
    const before = clock.position(4);

    run(2);

    expect(clock.position(4)).toBe(before);
  });

  test('names the chosen round at once, and the shown one as the playhead stands', () => {
    started(20);

    clock.seek(9);

    expect(clock.position(20)).toEqual({
      round: 9,
      shownRound: 1,
      mode: 'paused',
    });
    run(60);
    expect(clock.position(20)).toMatchObject({ round: 9, shownRound: 9 });
    expect(frames.size).toBe(0);
  });

  test.each<[number, number]>([
    [0, 1],
    [99, 4],
  ])('takes the chosen round %i as round %i of 4 closed', (chosen, round) => {
    started(4);

    clock.seek(chosen);

    expect(clock.position(4).round).toBe(round);
  });

  test('takes no choice while no round is closed', () => {
    started(0);

    clock.seek(3);

    expect(clock.position(0)).toEqual({
      round: 0,
      shownRound: 0,
      mode: 'forward',
    });
  });
});
