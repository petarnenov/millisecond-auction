import type { RoundRecord } from '../../match/scene';
import { RESOLVE_SECONDS, ROUND_SECONDS } from '../../replay/playhead';
import { smoothstep } from './effects';

export const TINT_ROUNDS = 4;
/** Low enough that no seat colour has to exceed 1 in a channel to reach it. */
export const CORE_LUMINANCE = 0.2;
/** How long the core takes to turn to the colour of the winners. */
export const CROWN_SECONDS = 1;

/** A colour in linear RGB. */
export type Rgb = readonly [number, number, number];

/**
 * How much each seat colours the core: its wins of the last rounds, faded in and out as the time
 * runs. Only at a jump of the playhead the hue may step; the brightness stays the same.
 */
export function tintWeights(
  rounds: readonly RoundRecord[],
  time: number,
  seats: number,
): readonly number[] {
  const weights = new Array<number>(seats).fill(0);
  const held = Math.min(time, rounds.length * ROUND_SECONDS);
  const newest = Math.floor(held / ROUND_SECONDS);
  const first = Math.max(0, newest - TINT_ROUNDS - 1);

  for (let index = first; index <= newest; index += 1) {
    const since = held - (index * ROUND_SECONDS + RESOLVE_SECONDS);
    const weight = rampOf(since) - rampOf(since - TINT_ROUNDS * ROUND_SECONDS);
    for (const bid of rounds[index]?.bids ?? []) {
      if (bid.outcome.kind !== 'won') continue;
      weights[bid.seat - 1] = (weights[bid.seat - 1] ?? 0) + weight;
    }
  }
  return weights;
}

/**
 * The weights on their way to equal ones of the winners, smoothly over the time since the last
 * round. Without a winner they stay as they are.
 */
export function crownedWeights(
  weights: readonly number[],
  winners: readonly number[] | null,
  secondsSinceEnd: number,
): readonly number[] {
  if (!winners?.length || secondsSinceEnd <= 0) return weights;
  const progress = smoothstep(secondsSinceEnd / CROWN_SECONDS);
  // Scaled to a total of at most 1, so that many recent wins do not hold the old hue.
  const total = weights.reduce((sum, weight) => sum + weight, 0);
  const scale = (1 - progress) / Math.max(1, total);
  const crown = progress / winners.length;
  return weights.map(
    (weight, seat) => weight * scale + (winners.includes(seat + 1) ? crown : 0),
  );
}

function rampOf(seconds: number): number {
  return Math.min(1, Math.max(0, seconds / ROUND_SECONDS));
}

export function luminance([red, green, blue]: Rgb): number {
  return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
}

/** The rest colour, mixed towards the seats by their weights, always equally bright. */
export function coreColour(
  weights: readonly number[],
  seatColours: readonly Rgb[],
  rest: Rgb,
): Rgb {
  const total = weights.reduce((sum, weight) => sum + weight, 0);
  const share = Math.min(1, total);
  const channel = (index: 0 | 1 | 2) => {
    const mixed = weights.reduce(
      (sum, weight, seat) =>
        sum + weight * (seatColours[seat]?.[index] ?? rest[index]),
      0,
    );
    const seats = total > 0 ? mixed / total : 0;
    return rest[index] * (1 - share) + seats * share;
  };
  return atLuminance([channel(0), channel(1), channel(2)], CORE_LUMINANCE);
}

function atLuminance(colour: Rgb, target: number): Rgb {
  const scale = target / luminance(colour);
  return [colour[0] * scale, colour[1] * scale, colour[2] * scale];
}
