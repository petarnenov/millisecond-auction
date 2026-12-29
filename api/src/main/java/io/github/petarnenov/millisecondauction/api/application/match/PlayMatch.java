package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.loop.MatchLoop;
import jakarta.inject.Singleton;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Plays a scheduled match and stores how it ended. It never throws. */
@Singleton
class PlayMatch {

  private static final Logger LOG = LoggerFactory.getLogger(PlayMatch.class);

  private final DecisionPorts decisionPorts;
  private final MatchRecords records;

  PlayMatch(DecisionPorts decisionPorts, MatchRecords records) {
    this.decisionPorts = decisionPorts;
    this.records = records;
  }

  void play(ScheduledMatch match) {
    try {
      records.finish(logOf(match));
    } catch (RuntimeException | Error failure) {
      // Every match that ends without a result is void, whatever the cause.
      LOG.error("Match {} is void", match.id().value(), failure);
      markVoid(match.id().value());
    }
  }

  private EventLog logOf(ScheduledMatch match) {
    MatchLoop loop = new MatchLoop(decisionPorts.open(match.strategiesBySeat()));
    return loop.play(match.id(), match.configuration());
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
