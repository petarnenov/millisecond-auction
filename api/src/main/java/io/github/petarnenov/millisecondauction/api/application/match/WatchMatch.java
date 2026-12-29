package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.application.live.EventStream;
import io.github.petarnenov.millisecondauction.api.application.live.LiveMatches;
import io.github.petarnenov.millisecondauction.api.application.live.MatchFeed;
import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import jakarta.inject.Singleton;
import java.util.UUID;

/** Follows the events of a match: its live feed while it has one, and else its stored log. */
@Singleton
public class WatchMatch {

  private final LiveMatches liveMatches;
  private final ReadEventLog storedLog;

  WatchMatch(LiveMatches liveMatches, ReadEventLog storedLog) {
    this.liveMatches = liveMatches;
    this.storedLog = storedLog;
  }

  public EventStream watch(UUID matchId, long fromSequence) {
    if (fromSequence < 1) {
      throw new InvalidMatchException("a sequence number starts at 1");
    }
    return liveMatches
        .find(matchId)
        .map(feed -> feed.from(fromSequence))
        .orElseGet(() -> storedStream(matchId, fromSequence));
  }

  // The stored lines start at the asked sequence number, so the stream starts at their first one.
  private EventStream storedStream(UUID matchId, long fromSequence) {
    return MatchFeed.finished(storedLog.read(matchId, fromSequence)).from(1);
  }
}
