package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.application.strategy.StrategyStore;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The transactions that open and end matches. */
@Singleton
public class MatchRecords {

  private static final Logger LOG = LoggerFactory.getLogger(MatchRecords.class);

  private final MatchStore matches;
  private final StrategyStore strategies;

  MatchRecords(MatchStore matches, StrategyStore strategies) {
    this.matches = matches;
    this.strategies = strategies;
  }

  @UsesStore
  @Transactional
  public ScheduledMatch open(MatchSetup setup) {
    List<StrategySource> sources = setup.strategyVersionIds().stream().map(this::sourceOf).toList();
    ScheduledMatch match = new ScheduledMatch(new MatchId(UUID.randomUUID()), setup, sources);
    matches.insert(match);
    return match;
  }

  /**
   * Stores the log and the standings together. Returns false, and stores nothing, when the match is
   * no longer running.
   */
  @UsesStore
  @Transactional
  public boolean finish(EventLog log) {
    UUID matchId = log.match().value();
    if (!matches.markFinished(matchId)) {
      LOG.warn("Match {} was no longer running, so its result is not stored", matchId);
      return false;
    }
    matches.appendEvents(log);
    matches.recordStandings(matchId, Standings.of(log));
    return true;
  }

  @UsesStore
  @Transactional
  public void markVoid(UUID matchId) {
    matches.markVoid(matchId);
  }

  @UsesStore
  @Transactional
  public void voidInterrupted() {
    long voided = matches.markEveryRunningMatchVoid();
    if (voided > 0) {
      LOG.warn("Matches left running and now void: {}", voided);
    }
  }

  private StrategySource sourceOf(UUID versionId) {
    return strategies
        .codeOf(versionId)
        .map(StrategyCode::source)
        .orElseThrow(UnknownStrategyException::new);
  }
}
