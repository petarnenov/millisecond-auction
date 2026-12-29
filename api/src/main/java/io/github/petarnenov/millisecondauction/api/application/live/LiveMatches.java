package io.github.petarnenov.millisecondauction.api.application.live;

import jakarta.inject.Singleton;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The feeds of the matches of this process that have not ended. A feed leaves the registry before
 * it ends, so whoever finds none reads what was stored before that.
 */
@Singleton
public class LiveMatches {

  private final Map<UUID, MatchFeed> feeds = new ConcurrentHashMap<>();

  public MatchFeed open(UUID matchId) {
    MatchFeed feed = new MatchFeed();
    feeds.put(matchId, feed);
    return feed;
  }

  public Optional<MatchFeed> find(UUID matchId) {
    return Optional.ofNullable(feeds.get(matchId));
  }

  public void finish(UUID matchId) {
    Optional.ofNullable(feeds.remove(matchId)).ifPresent(MatchFeed::finish);
  }

  public void abort(UUID matchId) {
    Optional.ofNullable(feeds.remove(matchId)).ifPresent(MatchFeed::abort);
  }
}
