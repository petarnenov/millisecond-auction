package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.application.live.LiveMatches;
import io.github.petarnenov.millisecondauction.api.application.live.MatchFeed;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import io.github.petarnenov.millisecondauction.engine.loop.MatchLoop;
import jakarta.inject.Singleton;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Plays a scheduled match, feeds its events to the viewers and stores how it ended. It never
 * throws.
 */
@Singleton
class PlayMatch {

  private static final Logger LOG = LoggerFactory.getLogger(PlayMatch.class);

  private final DecisionPorts decisionPorts;
  private final MatchRecords records;
  private final LiveMatches liveMatches;
  private final EventLogSerializer serializer = new EventLogSerializer();

  PlayMatch(DecisionPorts decisionPorts, MatchRecords records, LiveMatches liveMatches) {
    this.decisionPorts = decisionPorts;
    this.records = records;
    this.liveMatches = liveMatches;
  }

  void play(ScheduledMatch match, MatchFeed feed) {
    UUID matchId = match.id().value();
    boolean stored = false;
    try {
      stored = records.finish(logOf(match, feed));
    } catch (RuntimeException | Error failure) {
      // Every match that ends without a result is void, whatever the cause.
      LOG.error("Match {} is void", matchId, failure);
      markVoid(matchId);
    } finally {
      // Viewers may take the result as confirmed only when it is committed.
      if (stored) {
        liveMatches.finish(matchId);
      } else {
        liveMatches.abort(matchId);
      }
    }
  }

  private EventLog logOf(ScheduledMatch match, MatchFeed feed) {
    MatchLoop loop = new MatchLoop(decisionPorts.open(match.strategiesBySeat()));
    return loop.play(
        match.id(), match.configuration(), event -> feed.append(serializer.line(event)));
  }

  private void markVoid(UUID matchId) {
    // A shutdown interrupts this thread, and an interrupted thread gets no database connection.
    Thread.interrupted();
    try {
      records.markVoid(matchId);
    } catch (RuntimeException failure) {
      LOG.error("Match {} stays running until the next start of the API", matchId, failure);
    }
  }
}
