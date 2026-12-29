import type { MatchEvent } from './matchEvent';
import { applyEvent, emptyScene, type Scene } from './scene';

export interface Timeline {
  readonly newest: Scene;
  /** The scene after each closed round; the first one is the start of the match. */
  readonly closed: readonly Scene[];
}

export function emptyTimeline(): Timeline {
  return { newest: emptyScene(), closed: [] };
}

export function appendEvent(
  { newest, closed }: Timeline,
  event: MatchEvent,
): Timeline {
  const next = applyEvent(newest, event);
  return { newest: next, closed: closedAfter(closed, newest, next) };
}

export function closedRoundCount({ closed }: Timeline): number {
  return Math.max(0, closed.length - 1);
}

/** A round is closed by the first event of the next round, the last one by the end of the match. */
function closedAfter(
  closed: readonly Scene[],
  before: Scene,
  after: Scene,
): readonly Scene[] {
  if (!before.format) return [after];
  const nextRoundOpened =
    before.rounds.length > 0 && after.rounds.length > before.rounds.length;
  const kept = nextRoundOpened ? [...closed, before] : closed;
  if (!after.winners) return kept;
  return after.rounds.length === 0 ? [after] : [...kept, after];
}
