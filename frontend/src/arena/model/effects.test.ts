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
import {
  advancePlayhead,
  initialPlayhead,
  pause,
  play,
  ROUND_SECONDS,
  seek,
  type Playhead,
} from '../../replay/playhead';
import {
  CORE_LUMINANCE,
  coreColour,
  crownedWeights,
  luminance,
  TINT_ROUNDS,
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
 * Rounds, each with four won and four lost bids, a fee of every bot and two bankruptcies,
 * all at the highest brightness. The winning half of the bots changes every few rounds, so that
 * the hue of the core differs from one part of the match to another.
 */
function busyMatch(rounds: number): ArenaMatch {
  return matchOf(
    Array.from({ length: rounds }, (_, index) =>
      record(index + 1, {
        bids: SEATS.map((seat) =>
          bid(
            seat,
            STARTING_CREDITS,
            seat <= 4 === (Math.floor(index / TINT_ROUNDS) % 2 === 0)
              ? won
              : lost,
          ),
        ),
        fees: SEATS.map((seat) => ({ seat, amount: STARTING_CREDITS })),
        bankruptcies: [
          (index % SEATS.length) + 1,
          ((index + 3) % SEATS.length) + 1,
        ],
      }),
    ),
  );
}

const BUSY_MATCH = busyMatch(8);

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

/**
 * The smallest change between two samples that counts as abrupt, for each thing drawn. A smooth
 * change stays below it, and a full-strength thing that appears or goes out in one sample lies
 * above it. In reduced motion a bid is one dim point, at most 2.25 bright and 1.35 at rest, which
 * rises by up to 0.14 a sample; sparks and implosions draw nothing there.
 */
const ABRUPT = {
  bidLight: { full: 3, reduced: 0.5 },
  sparkLight: 1.5,
  implosionLight: 8,
  level: 0.1,
  // A channel of the core's linear colour. Playing fades the weights over a whole round, which
  // moves a channel of this match by less than 0.03 a sample; a jump to the other winners moves
  // red and blue by more than 0.2 at once.
  hue: 0.05,
};

/** Seat colours that set the two halves of the bots far apart, warm and cold. */
const HUE_SEATS: readonly Rgb[] = [
  [1, 0, 0],
  [1, 0.3, 0],
  [1, 1, 0],
  [1, 0, 0.3],
  [0, 0, 1],
  [0, 0.3, 1],
  [0, 1, 1],
  [0.3, 0, 1],
];
/** The colour of the core at rest, as arena/Core.tsx has it. */
const REST: Rgb = [0.12, 0.22, 0.5];
const CHANNELS = ['red', 'green', 'blue'] as const;

const isHue = (name: string) => name.startsWith('hue ');
const isBid = (name: string) => name.startsWith('bid ');
/** What a jump of the playhead may change at once: it moves to another state of the match. */
const isSteady = (name: string) => /^(heat|glyph|scar|hue) /.test(name);
/** The names of what lights up or goes out; a change of hue alone does neither. */
const ofBrightness = (names: readonly string[]) =>
  names.filter((name) => !isHue(name));

const SAMPLES_PER_SECOND = 240;

interface Signal {
  readonly value: number;
  readonly abrupt: number;
}

/** Everything that is drawn at a time, one signal for each thing that can light up alone. */
function signalsAt(
  match: ArenaMatch,
  time: number,
  motion: Motion,
  winners: readonly number[] | null = null,
): Map<string, Signal> {
  const effects = effectsAt(match, time, motion);
  const signals = new Map<string, Signal>();
  const light = (name: string, abrupt: number, own: readonly Effect[]) => {
    const value = particleLight(own, time, motion);
    signals.set(name, { value, abrupt });
  };

  signals.set('core', { value: coreFlash(effects), abrupt: ABRUPT.level });
  // In full motion the core has a hue of its own only after an ended match.
  if (motion === 'reduced' || winners) {
    const recent =
      motion === 'reduced'
        ? tintWeights(match.rounds, time, SEATS.length)
        : SEATS.map(() => 0);
    const sinceEnd = time - match.rounds.length * ROUND_SECONDS;
    const weights = crownedWeights(recent, winners, sinceEnd);
    const colour = coreColour(weights, HUE_SEATS, REST);
    CHANNELS.forEach((channel, index) => {
      const value = colour[index] ?? 0;
      signals.set(`hue ${channel}`, { value, abrupt: ABRUPT.hue });
    });
  }
  // The comet and what follows it are one light, which changes its form.
  const bids = new Map<string, Effect[]>();
  for (const each of effects) {
    if (each.bid === undefined) continue;
    const name = `bid ${String(each.round)} ${String(each.bid)}`;
    bids.set(name, [...(bids.get(name) ?? []), each]);
  }
  for (const [name, own] of bids) light(name, ABRUPT.bidLight[motion], own);
  const bankruptcies = bankruptciesOf(match.rounds);
  for (const seat of SEATS) {
    const bankruptAt = bankruptcies.find((each) => each.seat === seat)?.time;
    const gone = 1 - glyphPresence(time, bankruptAt);
    // Below zero, so that a bot that still stands is as dark as a signal that is not there.
    signals.set(`glyph ${String(seat)}`, {
      value: -gone,
      abrupt: ABRUPT.level,
    });
    signals.set(`scar ${String(seat)}`, { value: gone, abrupt: ABRUPT.level });
    const of = (kind: EffectKind) =>
      effects.filter((each) => each.kind === kind && each.seat === seat);
    signals.set(`heat ${String(seat)}`, {
      value: heatOf(effects, seat),
      abrupt: ABRUPT.level,
    });
    light(`sparks ${String(seat)}`, ABRUPT.sparkLight, of('heat'));
    light(`implosion ${String(seat)}`, ABRUPT.implosionLight, of('implosion'));
  }
  return signals;
}

/** The names of the signals that jump up, or down, from one sample to the next. */
function abruptChanges(
  before: ReadonlyMap<string, Signal>,
  now: ReadonlyMap<string, Signal>,
): { rises: string[]; falls: string[] } {
  const rises: string[] = [];
  const falls: string[] = [];
  for (const name of new Set([...before.keys(), ...now.keys()])) {
    const signal = now.get(name) ?? before.get(name);
    if (!signal) continue;
    const change = (now.get(name)?.value ?? 0) - (before.get(name)?.value ?? 0);
    if (change > signal.abrupt) rises.push(name);
    if (-change > signal.abrupt) falls.push(name);
  }
  return { rises, falls };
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

describe('flashes', () => {
  const SECONDS = BUSY_MATCH.rounds.length * ROUND_SECONDS + 3;

  /** The samples at which anything jumps up; jumps of one sample count as one. */
  function onsetSamples(motion: Motion): number[] {
    const onsets: number[] = [];
    let before = new Map<string, Signal>();
    for (let sample = 0; sample <= SECONDS * SAMPLES_PER_SECOND; sample += 1) {
      const now = signalsAt(BUSY_MATCH, sample / SAMPLES_PER_SECOND, motion);
      const { rises } = abruptChanges(before, now);
      if (ofBrightness(rises).length > 0) onsets.push(sample);
      before = now;
    }
    return onsets;
  }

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

describe('flashes of a playhead that is steered', () => {
  const MATCH = busyMatch(20);
  const LIMITS = { closed: MATCH.rounds.length, ended: true };

  type Command = (playhead: Playhead) => Playhead;
  /** What the viewer does at a sample, if anything. */
  type Script = (sample: number) => Command | undefined;

  const forward: Command = (playhead) => play(playhead, 'forward');
  const backward: Command = (playhead) => play(playhead, 'backward');
  const toRound =
    (round: number): Command =>
    (playhead) =>
      seek(playhead, round);
  const samples = (seconds: number) => Math.round(seconds * SAMPLES_PER_SECOND);

  /** The commands of a list, one every so many seconds, over and over from a start on. */
  const every =
    (seconds: number, commands: readonly Command[], from = 0): Script =>
    (sample) => {
      const since = sample - samples(from);
      if (since < 0 || since % samples(seconds) !== 0) return undefined;
      return commands[(since / samples(seconds)) % commands.length];
    };

  /** Plays to a time and pauses there. */
  function standingAt(time: number): Playhead {
    let playhead = initialPlayhead();
    for (let sample = 1; playhead.time < time - 1e-9; sample += 1) {
      playhead = advancePlayhead(playhead, sample / SAMPLES_PER_SECOND, LIMITS);
    }
    return { ...pause(playhead), now: 0, abruptMoments: [], jumpedAt: null };
  }

  function watch(
    script: Script,
    motion: Motion,
    start: Playhead,
    seconds: number,
    winners: readonly number[] | null = null,
  ) {
    const onsets: number[] = [];
    const falls: number[] = [];
    const stepped: string[] = [];
    let playhead = start;
    let before = signalsAt(MATCH, playhead.time, motion, winners);
    for (let sample = 0; sample <= samples(seconds); sample += 1) {
      const command = script(sample);
      if (command) playhead = command(playhead);
      const jumpedBefore = playhead.jumpedAt;
      playhead = advancePlayhead(playhead, sample / SAMPLES_PER_SECOND, LIMITS);
      const jumped = playhead.jumpedAt !== jumpedBefore;
      const now = signalsAt(MATCH, playhead.time, motion, winners);
      const changes = abruptChanges(before, now);
      if (ofBrightness(changes.rises).length > 0) onsets.push(sample);
      if (ofBrightness(changes.falls).length > 0) falls.push(sample);
      // Where the playhead jumps, the steady heat of a bot, its glyph, its scar and the hue of
      // the core may step. In reduced motion the points of the bids may also go out there, never
      // come on. Nothing else may step.
      const mayGoOut = (name: string) =>
        isSteady(name) || (motion === 'reduced' && isBid(name));
      stepped.push(
        ...changes.rises.filter((name) => !(jumped && isSteady(name))),
        ...changes.falls.filter((name) => !(jumped && mayGoOut(name))),
      );
      before = now;
    }
    return { onsets, falls, stepped, playhead };
  }

  const sweep = Array.from({ length: 20 }, (_, index) => toRound(index + 1));
  const longDrag = [...sweep, ...sweep.toReversed()];
  const farJumps = [2, 18, 5, 15, 1, 20].map(toRound);

  const SCRIPTS: readonly [string, Script, number, number][] = [
    ['normal play forward', every(100, [forward]), 0, 12],
    ['normal play backward', every(100, [backward]), 10, 11],
    ['a long fast drag to and fro', every(0.02, longDrag), 0, 8],
    ['a long slow drag to and fro', every(0.2, longDrag), 0, 10],
    [
      'jumps during play',
      every(0.8, [toRound(15), forward, toRound(3), backward]),
      4,
      10,
    ],
    ['jumps after jumps', every(0.3, farJumps), 4, 10],
    ['jumps a second apart', every(1.05, farJumps), 4, 10],
    [
      'quick changes to the next round and back',
      every(0.03, [toRound(9), toRound(10)]),
      4,
      6,
    ],
    [
      'quick changes to the previous round and back',
      every(0.15, [toRound(9), toRound(8)]),
      4,
      6,
    ],
    [
      'quick changes between neighbours right after a jump',
      (sample) =>
        sample === 0
          ? toRound(14)
          : every(0.03, [toRound(14), toRound(13), toRound(15)], 0.1)(sample),
      2,
      6,
    ],
    [
      'quick changes of the direction right after a jump',
      (sample) =>
        sample === 0
          ? toRound(14)
          : every(0.03, [backward, forward], 0.1)(sample),
      2,
      6,
    ],
  ];

  /** Around every moment of a round at which an effect starts or ends. */
  const TURNS: readonly [string, Script, number, number][] = [
    0, 0.2, 0.25, 0.45,
  ].flatMap((moment) =>
    [1 / SAMPLES_PER_SECOND, 0.02, 0.1].map(
      (pace): [string, Script, number, number] => [
        `changes of the direction every ${pace.toFixed(3)} s, ${String(moment)} s into a round`,
        every(pace, [forward, backward]),
        4 + moment - pace / 2,
        4,
      ],
    ),
  );

  describe.each<Motion>(['full', 'reduced'])('in %s motion', (motion) => {
    test.each([...SCRIPTS, ...TURNS])(
      'keeps %s to three onsets and three abrupt falls a second',
      (_, script, start, seconds) => {
        const seen = watch(script, motion, standingAt(start), seconds);

        expect(mostInOneSecond(seen.onsets)).toBeLessThanOrEqual(3);
        expect(mostInOneSecond(seen.falls)).toBeLessThanOrEqual(3);
        if (motion === 'reduced') expect(seen.stepped).toEqual([]);
      },
    );
  });

  /** The last round of the match ends here, and the core turns to the winners. */
  const END = MATCH.rounds.length * ROUND_SECONDS;
  const AT_THE_END: readonly [string, Script, number, number][] = [
    ['play over the end', every(100, [forward]), END - 2, 5],
    ['play back over the end', every(100, [backward]), END + 1.5, 5],
    [
      'quick changes of the direction in the middle of the change of colour',
      every(0.03, [backward, forward]),
      END + 0.5,
      4,
    ],
    [
      'jumps away from the end and play back to it',
      every(1.05, [toRound(2), toRound(20), forward]),
      END + 1.5,
      12,
    ],
    [
      'quick changes of the last round and play',
      every(0.15, [toRound(20), forward]),
      END + 1.5,
      6,
    ],
  ];

  describe.each<Motion>(['full', 'reduced'])(
    'of a match with a winner, in %s motion',
    (motion) => {
      test.each(AT_THE_END)(
        'keeps %s to the flash limits and steps the hue only at a jump',
        (_, script, start, seconds) => {
          const seen = watch(script, motion, standingAt(start), seconds, [5]);

          expect(mostInOneSecond(seen.onsets)).toBeLessThanOrEqual(3);
          expect(mostInOneSecond(seen.falls)).toBeLessThanOrEqual(3);
          expect(seen.stepped.filter(isHue)).toEqual([]);
          if (motion === 'reduced') expect(seen.stepped).toEqual([]);
        },
      );

      test('turns the core to the colour of the winner at its brightness', () => {
        const before = signalsAt(MATCH, END, motion, [5]);
        const crowned = signalsAt(MATCH, END + 1, motion, [5]);
        const colourOf = (signals: ReadonlyMap<string, Signal>) =>
          CHANNELS.map((channel) => signals.get(`hue ${channel}`)?.value ?? 0);

        const [red = 0, green = 0, blue = 0] = colourOf(crowned);
        expect(colourOf(crowned)).not.toEqual(colourOf(before));
        expect([red, green]).toEqual([0, 0]);
        expect(luminance([red, green, blue])).toBeCloseTo(CORE_LUMINANCE);
      });
    },
  );

  test('steps the hue of the core at a far jump, but not its brightness', () => {
    const standing = standingAt(1.9);
    const before = signalsAt(MATCH, standing.time, 'reduced');

    const jumped = advancePlayhead(
      seek(standing, 8),
      1 / SAMPLES_PER_SECOND,
      LIMITS,
    );
    const now = signalsAt(MATCH, jumped.time, 'reduced');

    const { rises, falls } = abruptChanges(before, now);
    expect(falls.filter(isHue)).toContain('hue red');
    expect(rises.filter(isHue)).toContain('hue blue');
    for (const signals of [before, now]) {
      const [red = 0, green = 0, blue = 0] = CHANNELS.map(
        (channel) => signals.get(`hue ${channel}`)?.value,
      );
      expect(luminance([red, green, blue])).toBeCloseTo(CORE_LUMINANCE);
      expect(signals.get('core')?.value).toBe(0);
    }
  });

  test('counts the points of the bids that go out at a far jump from a rest point', () => {
    const rest = 1.85;
    const standing = standingAt(rest);
    const before = signalsAt(MATCH, standing.time, 'reduced');

    const jumped = advancePlayhead(
      seek(standing, 14),
      1 / SAMPLES_PER_SECOND,
      LIMITS,
    );
    const { rises, falls } = abruptChanges(
      before,
      signalsAt(MATCH, jumped.time, 'reduced'),
    );
    const seen = watch(
      (sample) => (sample === 0 ? toRound(14) : undefined),
      'reduced',
      standingAt(rest),
      0,
    );

    expect(ofBrightness(falls).filter(isBid).toSorted()).toEqual(
      SEATS.map((_, index) => `bid 4 ${String(index)}`),
    );
    expect(rises.filter(isBid)).toEqual([]);
    expect(seen).toMatchObject({ falls: [0], stepped: [] });
  });

  test('sees the onsets and falls that a playhead without the limit would draw', () => {
    // Sets the time directly: across the decision of a round and back, twelve times a second.
    const times = [4.2, 4.3];
    let before = signalsAt(MATCH, 4.2, 'full');
    const onsets: number[] = [];
    const falls: number[] = [];
    for (let sample = 0; sample <= SAMPLES_PER_SECOND; sample += 1) {
      const time = times[Math.floor(sample / 20) % 2] ?? 0;
      const now = signalsAt(MATCH, time, 'full');
      const changes = abruptChanges(before, now);
      if (changes.rises.length > 0) onsets.push(sample);
      if (changes.falls.length > 0) falls.push(sample);
      before = now;
    }

    expect(mostInOneSecond(onsets)).toBeGreaterThan(3);
    expect(mostInOneSecond(falls)).toBeGreaterThan(3);
  });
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
