import { useEffect, useState, useSyncExternalStore } from 'react';
import { closedRoundCount, type Timeline } from '../match/timeline';
import { PlaybackClock, type Position } from './PlaybackClock';

/** One clock for a match page, limited to the closed rounds of its timeline. */
export function usePlayback(timeline: Timeline): PlaybackClock {
  const [clock] = useState(() => new PlaybackClock());
  const closed = closedRoundCount(timeline);
  const ended = timeline.newest.winners !== null;

  useEffect(() => {
    clock.start();
    return () => {
      clock.dispose();
    };
  }, [clock]);

  useEffect(() => {
    clock.setLimits({ closed, ended });
  }, [clock, closed, ended]);

  return clock;
}

export function usePosition(
  clock: PlaybackClock,
  timeline: Timeline,
): Position {
  return useSyncExternalStore(clock.subscribe, () =>
    clock.position(closedRoundCount(timeline)),
  );
}
