import { useEffect, useState } from 'react';
import { initialSnapshot, MatchFeed, type FeedSnapshot } from './matchFeed';

/** Renders at most once per animation frame, however fast the events arrive. */
export function useMatch(matchId: string): FeedSnapshot {
  const [snapshot, setSnapshot] = useState(initialSnapshot);

  useEffect(() => {
    const feed = new MatchFeed(matchId);
    let frame: number | undefined;
    feed.subscribe(() => {
      frame ??= requestAnimationFrame(() => {
        frame = undefined;
        setSnapshot(feed.snapshot());
      });
    });
    feed.start();

    return () => {
      feed.dispose();
      if (frame !== undefined) cancelAnimationFrame(frame);
    };
  }, [matchId]);

  return snapshot;
}
