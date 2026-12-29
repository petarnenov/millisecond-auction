import { describe, expect, test } from 'vitest';
import type { Bid, BidOutcome, RoundRecord } from '../../match/scene';
import {
  bankruptciesOf,
  coreFlash,
  drawnBids,
  effectsAt,
  glyphPresence,
  heatOf,
  intensity,
  MAX_DRAWN_BIDS,
  type ArenaMatch,
  type Effect,
  type EffectKind,
} from './effects';
import { botAngle, type Motion } from './layout';
import { createParticleBuffers, writeParticles } from './particles';
import { ROUND_SECONDS } from './playback';
import {
  CORE_LUMINANCE,
  coreColour,
  luminance,
  tintWeights,
  type Rgb,
} from './tint';

const STARTING_CREDITS = 100;
const SEATS = [1, 2, 3, 4, 5, 6, 7, 8];
const WHITE: readonly Rgb[] = SEATS.map(() => [1, 1, 1]);

const won: BidOutcome = { kind: 'won', paid: 1 };
const lost: BidOutcome = { kind: 'lost' };

const bid = (
  seat: number,
  price: number,
  outcome: BidOutcome,
  job = 1,
): Bid => ({
  seat,
  job,
  price,
  outcome,
});

const record = (
  round: number,
  parts: Partial<RoundRecord> = {},
): RoundRecord => ({
  round,
  clearingPrice: null,
  bids: [],
  failures: [],
  fees: [],
  bankruptcies: [],
  credits: SEATS.map(() => STARTING_CREDITS),
  ...parts,
});

const matchOf = (rounds: readonly RoundRecord[]): ArenaMatch => ({
  rounds,
  startingCredits: STARTING_CREDITS,
});

/**
 * Eight rounds, each with four won and four lost bids, a fee of every bot and two bankruptcies,
 * all at the highest brightness.
 */
const BUSY_MATCH = matchOf(
  Array.from({ length: 8 }, (_, index) =>
    record(index + 1, {
      bids: SEATS.map((seat) =>
        bid(seat, STARTING_CREDITS, seat <= 4 ? won : lost),
      ),
      fees: SEATS.map((seat) => ({ seat, amount: STARTING_CREDITS })),
      bankruptcies: [index + 1, ((index + 3) % SEATS.length) + 1],
    }),
  ),
);

const buffers = createParticleBuffers();

/** The summed brightness of the particles of some effects, as they are written to be drawn. */
function particleLight(
  effects: readonly Effect[],
  time: number,
  motion: Motion,
): number {
  const scene = { botCount: SEATS.length, time, motion };
  const count = writeParticles(
    effects,
    { ...scene, share: 1, colours: WHITE },
    buffers,
  );
  return buffers.tints
    .subarray(0, count * 3)
    .reduce((sum, each) => sum + each, 0);
}

describe('flashes', () => {
  const SAMPLES_PER_SECOND = 240;
  const SECONDS = BUSY_MATCH.rounds.length * ROUND_SECONDS + 3;

  /**
   * The smallest rise between two samples that counts as an onset, for each thing drawn. A smooth
   * rise stays far below it, and an appearance at full brightness lies far above it.
   */
  const ONSET = { bidLight: 3, sparkLight: 1.5, implosionLight: 8, level: 0.1 };

  interface Signal {
    readonly value: number;
    readonly onset: number;
  }

  /** Everything that is drawn at a time, one signal for each thing that can light up alone. */
  function signalsAt(time: number, motion: Motion): Map<string, Signal> {
    const effects = effectsAt(BUSY_MATCH, time, motion);
    const signals = new Map<string, Signal>();
    const light = (
      name: string,
      onset: number,
      own: (each: Effect) => boolean,
    ) => {
      const value = particleLight(effects.filter(own), time, motion);
      signals.set(name, { value, onset });
    };

    signals.set('core', { value: coreFlash(effects), onset: ONSET.level });
    for (const { round } of BUSY_MATCH.rounds) {
      for (const index of SEATS.keys()) {
        // The comet and what follows it are one light, which changes its form.
        light(
          `bid ${String(round)} ${String(index)}`,
          ONSET.bidLight,
          (each) => each.round === round && each.bid === index,
        );
      }
    }
    for (const seat of SEATS) {
      const of = (kind: EffectKind) => (each: Effect) =>
        each.kind === kind && each.seat === seat;
      signals.set(`heat ${String(seat)}`, {
        value: heatOf(effects, seat),
        onset: ONSET.level,
      });
      light(`sparks ${String(seat)}`, ONSET.sparkLight, of('heat'));
      light(`implosion ${String(seat)}`, ONSET.implosionLight, of('implosion'));
    }
    return signals;
  }

  /** The samples at which anything jumps up; jumps of one sample count as one. */
  function onsetSamples(motion: Motion): number[] {
    const onsets: number[] = [];
    let before = new Map<string, Signal>();
    for (let sample = 0; sample <= SECONDS * SAMPLES_PER_SECOND; sample += 1) {
      const now = signalsAt(sample / SAMPLES_PER_SECOND, motion);
      const jumps = [...now].some(
        ([name, { value, onset }]) =>
          value - (before.get(name)?.value ?? 0) > onset,
      );
      if (jumps) onsets.push(sample);
      before = now;
    }
    return onsets;
  }

  const mostInOneSecond = (samples: readonly number[]) =>
    Math.max(
      0,
      ...samples.map(
        (first) =>
          samples.filter(
            (each) => each >= first && each <= first + SAMPLES_PER_SECOND,
          ).length,
      ),
    );

  /** The moment at which the bids of each round are decided. */
  const RESOLUTIONS = BUSY_MATCH.rounds.map(
    (_, index) => (index * ROUND_SECONDS + 0.25) * SAMPLES_PER_SECOND,
  );

  test.each<[Motion, readonly number[]]>([
    ['full', RESOLUTIONS],
    ['reduced', []],
  ])(
    'in %s motion at most three onsets happen in any second, all bots and kinds together',
    (motion, expected) => {
      const onsets = onsetSamples(motion);

      expect(mostInOneSecond(onsets)).toBeLessThanOrEqual(3);
      expect(onsets).toEqual(expected);
    },
  );
});

describe('more bids than are drawn', () => {
  const BIDS = 200;

  /** Winners with the lowest prices: bid number n has the price n + 1. */
  const crowded = (winners: number) =>
    record(1, {
      bids: Array.from({ length: BIDS }, (_, index) =>
        bid(
          (index % SEATS.length) + 1,
          index + 1,
          index < winners ? won : lost,
        ),
      ),
    });

  const range = (from: number, to: number) =>
    Array.from({ length: to - from }, (_, index) => from + index);

  const drawnBy = (round: RoundRecord, time: number, kind: EffectKind) =>
    effectsAt(matchOf([round]), time, 'full')
      .filter((effect) => effect.kind === kind)
      .map((effect) => effect.bid ?? -1)
      .toSorted((a, b) => a - b);

  test('keeps every winner, also the cheapest ones, then the highest prices', () => {
    const round = crowded(5);

    expect(drawnBids(round).toSorted((a, b) => a - b)).toEqual([
      ...range(0, 5),
      ...range(BIDS - MAX_DRAWN_BIDS + 5, BIDS),
    ]);
    expect(drawnBy(round, 0.3, 'dock')).toEqual(range(0, 5));
  });

  test('draws every winner when there are more winners than the limit', () => {
    const round = crowded(150);

    expect(drawnBy(round, 0.1, 'comet')).toEqual(range(0, 150));
    expect(drawnBy(round, 0.3, 'dock')).toEqual(range(0, 150));
    expect(drawnBy(round, 0.3, 'shatter')).toEqual([]);
  });
});

describe('brightness', () => {
  test('rises with the price up to the starting credits', () => {
    const levels = [0, 1, 10, 50, 99, 100].map((price) =>
      intensity(price, STARTING_CREDITS),
    );

    expect(levels).toEqual([...new Set(levels)].toSorted((a, b) => a - b));
    expect([levels[0], levels.at(-1)]).toEqual([0, 1]);
    expect(intensity(1000, STARTING_CREDITS)).toBe(1);
    expect(intensity(5, 0)).toBe(0);
  });

  test('makes the comet of a higher bid brighter', () => {
    const match = matchOf([
      record(1, { bids: [bid(1, 5, won), bid(2, 50, won)] }),
    ]);
    const comets = effectsAt(match, 0.2, 'full');

    const [cheap = 0, dear = 0] = comets
      .toSorted((a, b) => (a.bid ?? 0) - (b.bid ?? 0))
      .map((comet) => particleLight([comet], 0.2, 'full'));

    expect(dear).toBeGreaterThan(cheap);
  });
});

describe('reduced motion', () => {
  const kindsOfTheMatch = (motion: Motion) =>
    new Set(
      Array.from({ length: 100 }, (_, index) =>
        effectsAt(BUSY_MATCH, index * 0.05, motion),
      )
        .flat()
        .map((effect) => effect.kind),
    );

  test('has no shockwave, dock or shatter', () => {
    expect(kindsOfTheMatch('reduced')).toEqual(
      new Set(['comet', 'settle', 'fade', 'heat', 'implosion']),
    );
    expect(kindsOfTheMatch('full')).toEqual(
      new Set(['comet', 'dock', 'shockwave', 'shatter', 'heat', 'implosion']),
    );
  });

  test('keeps the bots on their places', () => {
    const angle = (motion: Motion, time: number) =>
      botAngle(3, { botCount: SEATS.length, time, motion });

    expect(angle('reduced', 20)).toBe(angle('reduced', 0));
    expect(angle('full', 20)).not.toBe(angle('full', 0));
  });

  test('keeps the core equally bright over a whole match, changing its colour smoothly', () => {
    const colours: readonly Rgb[] = [
      [1, 0, 0],
      [0, 1, 0],
    ];
    const rounds = [1, 2, 1, 2, 1, 2].map((seat, index) =>
      record(index + 1, { bids: [bid(seat, 10, won)] }),
    );
    const samples = Array.from({ length: 480 }, (_, index) => index / 60);

    const seen = samples.map((time) => ({
      colour: coreColour(
        tintWeights(rounds, time, 2),
        colours,
        [0.1, 0.2, 0.5],
      ),
      flash: coreFlash(effectsAt(matchOf(rounds), time, 'reduced')),
    }));

    for (const [index, { colour, flash }] of seen.entries()) {
      expect(flash).toBe(0);
      expect(luminance(colour)).toBeCloseTo(CORE_LUMINANCE);
      const before = seen[index - 1]?.colour ?? colour;
      colour.forEach((channel, each) => {
        expect(Math.abs(channel - (before[each] ?? 0))).toBeLessThan(0.1);
      });
    }
    expect(
      new Set(seen.map(({ colour }) => colour.join())).size,
    ).toBeGreaterThan(2);
  });

  test('tints the core with the winners of the last four rounds only', () => {
    const rounds = [
      record(1, { bids: [bid(1, 10, won), bid(2, 10, lost)] }),
      ...[2, 3, 4, 5, 6].map((round) => record(round)),
    ];
    const at = (time: number) => tintWeights(rounds, time, 2);

    expect(at(0.2)).toEqual([0, 0]);
    expect(at(1.5)).toEqual([1, 0]);
    expect(at(3)).toEqual([0, 0]);
  });
});

describe('the life of an effect', () => {
  const match = matchOf([
    record(1, {
      bids: [bid(1, 100, won), bid(2, 100, lost)],
      fees: [{ seat: 1, amount: 10 }],
      bankruptcies: [2],
    }),
  ]);
  const activeAt = (time: number, motion: Motion) =>
    effectsAt(match, time, motion).map((effect) => effect.kind);

  test.each<[EffectKind, Motion, number, number]>([
    ['comet', 'full', 0, 0.25],
    ['dock', 'full', 0.25, 0.45],
    ['shockwave', 'full', 0.25, 1.25],
    ['shatter', 'full', 0.25, 0.75],
    ['settle', 'reduced', 0.25, 0.5],
    ['fade', 'reduced', 0.25, 0.5],
    ['heat', 'full', 0.5, 2],
    ['implosion', 'full', 0.5, 1.5],
  ])('keeps %s in %s motion from %s s to %s s', (kind, motion, from, to) => {
    expect(activeAt(from, motion)).toContain(kind);
    expect(activeAt(to - 0.01, motion)).toContain(kind);
    expect(activeAt(to, motion)).not.toContain(kind);
  });

  test('flashes the core less and less while the shockwave lasts', () => {
    const flashes = [0.25, 0.5, 0.75, 1, 1.24].map((time) =>
      coreFlash(effectsAt(match, time, 'full')),
    );

    expect(flashes).toEqual([...new Set(flashes)].toSorted((a, b) => b - a));
    expect(flashes[0]).toBe(1);
    expect(flashes.at(-1)).toBeCloseTo(0);
  });
});

test('keeps a bot equally hot while the same fee is charged in every round', () => {
  const match = matchOf(
    Array.from({ length: 8 }, (_, index) =>
      record(index + 1, { fees: [{ seat: 1, amount: 10 }] }),
    ),
  );
  // Three rounds of heat overlap from 1.5 s until the last fee starts at 4 s.
  const times = Array.from({ length: 50 }, (_, index) => 1.5 + index * 0.05);

  for (const time of times) {
    expect(heatOf(effectsAt(match, time, 'full'), 1)).toBeCloseTo(
      intensity(10, STARTING_CREDITS),
    );
  }
});

describe('the glyph of a bot', () => {
  const [bankruptcy] = bankruptciesOf([
    record(1),
    record(2),
    record(3, { bankruptcies: [2] }),
  ]);

  test('implodes half a second into the round of the bankruptcy', () => {
    expect(bankruptcy).toEqual({ seat: 2, time: 1.5 });
  });

  test.each<[number, number | undefined, number]>([
    [0, 1.5, 1],
    [1.5, 1.5, 1],
    [2, 1.5, 0.5],
    [2.5, 1.5, 0],
    [10, 1.5, 0],
    [10, undefined, 1],
  ])(
    'at %s s with a bankruptcy at %s s is %s present',
    (time, at, presence) => {
      expect(glyphPresence(time, at)).toBe(presence);
    },
  );
});
