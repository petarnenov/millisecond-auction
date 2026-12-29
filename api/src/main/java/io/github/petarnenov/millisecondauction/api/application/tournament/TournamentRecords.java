package io.github.petarnenov.millisecondauction.api.application.tournament;

import io.github.petarnenov.millisecondauction.api.application.match.MatchStore;
import io.github.petarnenov.millisecondauction.api.application.match.ScheduledMatch;
import io.github.petarnenov.millisecondauction.api.application.match.UnknownStrategyException;
import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.application.strategy.StrategyStore;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentSetup;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.UUID;

/** The transaction that opens a tournament with all its matches. */
@Singleton
class TournamentRecords {

  private final TournamentStore tournaments;
  private final MatchStore matches;
  private final StrategyStore strategies;

  TournamentRecords(TournamentStore tournaments, MatchStore matches, StrategyStore strategies) {
    this.tournaments = tournaments;
    this.matches = matches;
    this.strategies = strategies;
  }

  @UsesStore
  @Transactional
  public ScheduledTournament open(TournamentSetup setup) {
    List<ScheduledMatch> scheduled = setup.matchSetups().stream().map(this::scheduled).toList();
    ScheduledTournament tournament = new ScheduledTournament(UUID.randomUUID(), setup, scheduled);
    scheduled.forEach(matches::insert);
    tournaments.insert(tournament);
    return tournament;
  }

  private ScheduledMatch scheduled(MatchSetup setup) {
    List<StrategySource> sources = setup.strategyVersionIds().stream().map(this::sourceOf).toList();
    return new ScheduledMatch(new MatchId(UUID.randomUUID()), setup, sources);
  }

  private StrategySource sourceOf(UUID versionId) {
    return strategies
        .codeOf(versionId)
        .map(StrategyCode::source)
        .orElseThrow(UnknownStrategyException::new);
  }
}
