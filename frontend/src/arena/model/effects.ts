import type { Bid, RoundRecord } from '../../match/scene';
import type { Motion } from './layout';
import { ROUND_SECONDS } from './playback';

export const RESOLVE_SECONDS = 0.25;
export const MAX_DRAWN_BIDS = 128;

export type EffectKind =
  | 'comet'
  | 'dock'
  | 'shockwave'
  | 'shatter'
  | 'settle'
  | 'fade'
  | 'heat'
  | 'implosion';

export interface EffectTiming {
  /** Seconds after the start of the round of the event. */
  readonly startsAt: number;
  readonly seconds: number;
  /** Whether the effect appears at full brightness instead of rising to it. */
  readonly abruptOnset: boolean;
}

// No flash may repeat more than three times a second, all bots and kinds together. So every
// abrupt effect starts at the same moment of a round, and every other one rises smoothly.
export const EFFECT_TIMING: Readonly<Record<EffectKind, EffectTiming>> = {
  comet: { startsAt: 0, seconds: RESOLVE_SECONDS, abruptOnset: false },
  dock: { startsAt: RESOLVE_SECONDS, seconds: 0.2, abruptOnset: true },
  shockwave: { startsAt: RESOLVE_SECONDS, seconds: 1, abruptOnset: true },
  shatter: { startsAt: RESOLVE_SECONDS, seconds: 0.5, abruptOnset: true },
  settle: { startsAt: RESOLVE_SECONDS, seconds: 0.25, abruptOnset: false },
  fade: { startsAt: RESOLVE_SECONDS, seconds: 0.25, abruptOnset: false },
  // Three rounds long, so that the heat of equal fees in a row adds up to a constant.
  heat: {
    startsAt: ROUND_SECONDS,
    seconds: 3 * ROUND_SECONDS,
    abruptOnset: false,
  },
  implosion: { startsAt: ROUND_SECONDS, seconds: 1, abruptOnset: false },
};

export const LONGEST_EFFECT_SECONDS = Math.max(
  ...Object.values(EFFECT_TIMING).map(
    ({ startsAt, seconds }) => startsAt + seconds,
  ),
);

// The sum of three squared sine envelopes a third of their length apart.
const OVERLAPPING_HEAT = 1.5;

export interface Effect {
  readonly kind: EffectKind;
  /** The number of the round of the event. */
  readonly round: number;
  readonly seat: number;
  /** From 0 up to 1. */
  readonly progress: number;
  /** From 0 to 1. */
  readonly strength: number;
  /** The index of the bid in its round, for the effects of a bid. */
  readonly bid?: number;
}

/** The part of a match that may be played: its closed rounds. */
export interface ArenaMatch {
  readonly rounds: readonly RoundRecord[];
  readonly startingCredits: number;
}

export interface Bankruptcy {
  readonly seat: number;
  /** The playhead time at which the implosion starts. */
  readonly time: number;
}

type Cause = Pick<Effect, 'seat' | 'strength' | 'bid'>;

interface TimedCause {
  readonly kind: EffectKind;
  readonly cause: Cause;
}

const RESOLUTIONS = {
  full: { won: ['dock', 'shockwave'], lost: ['shatter'], open: [] },
  reduced: { won: ['settle'], lost: ['fade'], open: [] },
} as const;

/** One scale for prices and fees: brighter for more, at its maximum from the starting credits. */
export function intensity(amount: number, startingCredits: number): number {
  if (amount <= 0 || startingCredits <= 0) return 0;
  return Math.min(1, Math.log1p(amount) / Math.log1p(startingCredits));
}

const drawnCache = new WeakMap<RoundRecord, readonly number[]>();

/** The indices of the bids to draw: every winner first, then the highest prices. */
export function drawnBids(record: RoundRecord): readonly number[] {
  const cached = drawnCache.get(record);
  if (cached) return cached;

  const ranked = record.bids
    .map((bid, index) => ({ bid, index }))
    .sort(
      (first, second) =>
        rankOf(second.bid) - rankOf(first.bid) ||
        second.bid.price - first.bid.price,
    );
  const winners = record.bids.filter((bid) => rankOf(bid) === 1).length;
  const drawn = ranked
    .slice(0, Math.max(MAX_DRAWN_BIDS, winners))
    .map(({ index }) => index);
  drawnCache.set(record, drawn);
  return drawn;
}

function rankOf({ outcome }: Bid): number {
  return outcome.kind === 'won' ? 1 : 0;
}

/** Every effect that is visible at a playhead time, each made from one record of a closed round. */
export function effectsAt(
  { rounds, startingCredits }: ArenaMatch,
  time: number,
  motion: Motion,
): readonly Effect[] {
  const effects: Effect[] = [];
  const newest = Math.floor(time / ROUND_SECONDS);
  const lookBack = Math.ceil(LONGEST_EFFECT_SECONDS / ROUND_SECONDS);
  const last = Math.min(newest, rounds.length - 1);

  for (let index = Math.max(0, newest - lookBack); index <= last; index += 1) {
    const record = rounds[index];
    if (!record) continue;
    const elapsed = time - index * ROUND_SECONDS;
    for (const { kind, cause } of causesOf(record, startingCredits, motion)) {
      const { startsAt, seconds } = EFFECT_TIMING[kind];
      const progress = (elapsed - startsAt) / seconds;
      if (progress >= 0 && progress < 1) {
        effects.push({ kind, round: record.round, progress, ...cause });
      }
    }
  }
  return effects;
}

function* causesOf(
  record: RoundRecord,
  startingCredits: number,
  motion: Motion,
): Generator<TimedCause> {
  for (const index of drawnBids(record)) {
    const bid = record.bids[index];
    if (!bid) continue;
    const strength = intensity(bid.price, startingCredits);
    const cause = { seat: bid.seat, strength, bid: index };
    yield { kind: 'comet', cause };
    for (const kind of RESOLUTIONS[motion][bid.outcome.kind]) {
      yield { kind, cause };
    }
  }
  for (const { seat, amount } of record.fees) {
    const strength = intensity(amount, startingCredits);
    yield { kind: 'heat', cause: { seat, strength } };
  }
  for (const seat of record.bankruptcies) {
    yield { kind: 'implosion', cause: { seat, strength: 1 } };
  }
}

export function smoothstep(value: number): number {
  const clamped = Math.min(1, Math.max(0, value));
  return clamped * clamped * (3 - 2 * clamped);
}

/** How hot a bot is, from 0 to 1. */
export function heatOf(effects: readonly Effect[], seat: number): number {
  let heat = 0;
  for (const effect of effects) {
    if (effect.kind !== 'heat' || effect.seat !== seat) continue;
    const envelope = Math.sin(Math.PI * effect.progress) ** 2;
    heat += (effect.strength * envelope) / OVERLAPPING_HEAT;
  }
  return Math.min(1, heat);
}

/** The strongest shockwave at this moment, which makes the core flash. */
export function coreFlash(effects: readonly Effect[]): number {
  let flash = 0;
  for (const effect of effects) {
    if (effect.kind !== 'shockwave') continue;
    flash = Math.max(flash, effect.strength * (1 - effect.progress) ** 2);
  }
  return flash;
}

export function bankruptciesOf(
  rounds: readonly RoundRecord[],
): readonly Bankruptcy[] {
  return rounds.flatMap(({ bankruptcies }, index) =>
    bankruptcies.map((seat) => ({
      seat,
      time: index * ROUND_SECONDS + EFFECT_TIMING.implosion.startsAt,
    })),
  );
}

/** 1 while the glyph of a bot stands, 0 once it has imploded. */
export function glyphPresence(
  time: number,
  bankruptAt: number | undefined,
): number {
  if (bankruptAt === undefined) return 1;
  const gone = (time - bankruptAt) / EFFECT_TIMING.implosion.seconds;
  return 1 - smoothstep(gone);
}
