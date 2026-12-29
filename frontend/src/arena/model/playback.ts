import type { RoundRecord, Scene } from '../../match/scene';

export const ROUND_SECONDS = 0.5;
export const MAX_FRAME_SECONDS = 0.1;

export interface Standing {
  readonly credits: number;
  readonly bankrupt: boolean;
}

export interface LabelledSeat {
  readonly seat: number;
  readonly startingCredits: number;
}

/** A round is closed once no event can change it any more. */
export function closedRoundCount({ rounds, winners }: Scene): number {
  return winners ? rounds.length : Math.max(0, rounds.length - 1);
}

/** After the end the playhead runs on, so that the last effects finish and the bots keep orbiting. */
export function playheadLimit(closedCount: number, ended: boolean): number {
  return ended ? Number.POSITIVE_INFINITY : closedCount * ROUND_SECONDS;
}

export function advancePlayhead(
  time: number,
  frameSeconds: number,
  limit: number,
): number {
  const step = Math.min(Math.max(frameSeconds, 0), MAX_FRAME_SECONDS);
  return Math.max(time, Math.min(time + step, limit));
}

export function shownRoundIndex(
  time: number,
  closedCount: number,
): number | undefined {
  if (closedCount === 0) return undefined;
  return Math.min(Math.floor(time / ROUND_SECONDS), closedCount - 1);
}

/** What the label of a seat says at the shown round. */
export function standingAt(
  rounds: readonly RoundRecord[],
  shown: number | undefined,
  { seat, startingCredits }: LabelledSeat,
): Standing {
  const played = shown === undefined ? [] : rounds.slice(0, shown + 1);
  return {
    credits: played.at(-1)?.credits[seat - 1] ?? startingCredits,
    bankrupt: played.some((record) => record.bankruptcies.includes(seat)),
  };
}
