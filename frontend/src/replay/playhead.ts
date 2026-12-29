export const ROUND_SECONDS = 0.5;
export const MAX_FRAME_SECONDS = 0.1;
/** How long after the start of its round the bids are decided. */
export const RESOLVE_SECONDS = 0.25;
/** Where a chosen round comes to rest, after the start of the round: just after its decision. */
export const REST_SECONDS = 0.35;
/** How long after the last round of an ended match its last effects are over. */
export const END_SECONDS = 1.5;
/** How far before and after the start of a chosen round the playhead still plays the way there. */
export const NEAR_BEFORE_SECONDS = 0.5;
export const NEAR_AFTER_SECONDS = 1;
export const SECONDS_BETWEEN_JUMPS = 1;
/** In no second, both ends included, are there more jumps and crossed decisions than this. */
export const MAX_ABRUPT_MOMENTS = 3;

// Keeps a sum of frame times that falls just short of a second from counting as longer.
const ROUNDING_SECONDS = 1e-6;

// A playhead that waits for the next round stays in the round it shows when that round comes.
const WAIT_BEFORE_NEXT_ROUND_SECONDS = 0.001;

export type Direction = 'forward' | 'backward';
export type Mode = Direction | 'paused';

export interface Limits {
  readonly closed: number;
  readonly ended: boolean;
}

export interface Playhead {
  readonly time: number;
  readonly mode: Mode;
  /** The chosen round the playhead is on its way to. */
  readonly seekRound: number | null;
  /** The moment of the newest frame, in seconds. */
  readonly now: number;
  readonly jumpedAt: number | null;
  /** The moments of the latest jumps and crossed decisions, the oldest first. */
  readonly abruptMoments: readonly number[];
}

export function initialPlayhead(): Playhead {
  return {
    time: 0,
    mode: 'forward',
    seekRound: null,
    now: 0,
    jumpedAt: null,
    abruptMoments: [],
  };
}

/** A way to a chosen round is finished first. */
export function play(playhead: Playhead, mode: Direction): Playhead {
  return { ...playhead, mode };
}

export function pause(playhead: Playhead): Playhead {
  return { ...playhead, mode: 'paused', seekRound: null };
}

export function seek(playhead: Playhead, round: number): Playhead {
  return { ...playhead, mode: 'paused', seekRound: round };
}

/** Starts the time of the next frame here, after a while without frames. */
export function resumeAt(playhead: Playhead, now: number): Playhead {
  return { ...playhead, now };
}

export function advancePlayhead(
  playhead: Playhead,
  now: number,
  limits: Limits,
): Playhead {
  const step = Math.min(Math.max(now - playhead.now, 0), MAX_FRAME_SECONDS);
  const current = { ...playhead, now };
  return current.seekRound === null
    ? playOn(current, step, limits)
    : travel(current, step, limits);
}

export function isMoving(
  { time, mode, seekRound }: Playhead,
  limits: Limits,
): boolean {
  if (seekRound !== null || mode === 'backward') return true;
  return mode === 'forward' && (limits.ended || time < endOf(limits));
}

/** The number of the round in which a time lies, 0 while no round is closed. */
export function roundAt(time: number, closed: number): number {
  return Math.min(Math.floor(time / ROUND_SECONDS) + 1, closed);
}

function playOn(playhead: Playhead, step: number, limits: Limits): Playhead {
  const { time, mode } = playhead;
  if (mode === 'paused') return playhead;
  if (mode === 'backward') {
    const moved = moveTo(playhead, Math.max(0, time - step), limits);
    return moved.time === 0 ? pause(moved) : moved;
  }
  const end = endOf(limits);
  const moved = moveTo(
    playhead,
    Math.max(time, Math.min(time + step, end)),
    limits,
  );
  return limits.ended && moved.time >= end ? pause(moved) : moved;
}

/** Where playing forwards stops: for good in an ended match, else until the next round closes. */
function endOf({ closed, ended }: Limits): number {
  return (
    closed * ROUND_SECONDS +
    (ended ? END_SECONDS : -WAIT_BEFORE_NEXT_ROUND_SECONDS)
  );
}

function travel(playhead: Playhead, step: number, limits: Limits): Playhead {
  const { time, seekRound } = playhead;
  if (seekRound === null) return playhead;
  const start = (seekRound - 1) * ROUND_SECONDS;
  if (time < start - NEAR_BEFORE_SECONDS) return jump(playhead, start);
  if (time > start + NEAR_AFTER_SECONDS) {
    return jump(playhead, start + 2 * ROUND_SECONDS);
  }
  const rest = start + REST_SECONDS;
  const next =
    time < rest ? Math.min(time + step, rest) : Math.max(time - step, rest);
  const moved = moveTo(playhead, next, limits);
  return moved.time === rest ? { ...moved, seekRound: null } : moved;
}

function jump(playhead: Playhead, time: number): Playhead {
  const { now, jumpedAt } = playhead;
  const tooSoon = jumpedAt !== null && now - jumpedAt < SECONDS_BETWEEN_JUMPS;
  if (tooSoon || !mayBeAbrupt(playhead)) return playhead;
  return { ...abruptlyAt(playhead, time), jumpedAt: now };
}

/** Moves the playhead, or leaves it before a decision that would be one too many. */
function moveTo(
  playhead: Playhead,
  time: number,
  { closed }: Limits,
): Playhead {
  if (decidedAt(time, closed) === decidedAt(playhead.time, closed)) {
    return { ...playhead, time };
  }
  return mayBeAbrupt(playhead) ? abruptlyAt(playhead, time) : playhead;
}

/** How many of the closed rounds have their bids decided at a time. */
function decidedAt(time: number, closed: number): number {
  const passed = Math.floor((time - RESOLVE_SECONDS) / ROUND_SECONDS) + 1;
  return Math.min(Math.max(passed, 0), closed);
}

function mayBeAbrupt({ now, abruptMoments }: Playhead): boolean {
  const oldest = abruptMoments.at(-MAX_ABRUPT_MOMENTS);
  return oldest === undefined || now - oldest > 1 + ROUNDING_SECONDS;
}

function abruptlyAt(playhead: Playhead, time: number): Playhead {
  const abruptMoments = [...playhead.abruptMoments, playhead.now].slice(
    -MAX_ABRUPT_MOMENTS,
  );
  return { ...playhead, time, abruptMoments };
}
