package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament;

import io.github.petarnenov.millisecondauction.api.application.match.ScheduledMatch;
import io.github.petarnenov.millisecondauction.api.application.tournament.ScheduledTournament;
import io.github.petarnenov.millisecondauction.api.application.tournament.TournamentStore;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentReport;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentSetup;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import jakarta.inject.Singleton;
import java.util.Optional;
import java.util.UUID;

@Singleton
final class JdbcTournamentStore implements TournamentStore {

  private final TournamentRepository tournaments;

  JdbcTournamentStore(TournamentRepository tournaments) {
    this.tournaments = tournaments;
  }

  @Override
  public void insert(ScheduledTournament tournament) {
    TournamentSetup setup = tournament.setup();
    ThinkingFeeRate fee = setup.thinkingFee();
    tournaments.save(
        new TournamentRow(tournament.id(), setup.seed(), fee.credits(), fee.instructions()));
    int place = 1;
    for (UUID versionId : setup.strategyVersionIds()) {
      tournaments.insertParticipant(tournament.id(), place++, versionId);
    }
    int position = 1;
    for (ScheduledMatch match : tournament.matches()) {
      tournaments.insertMatch(tournament.id(), position++, match.id().value());
    }
  }

  @Override
  public Optional<TournamentReport> find(UUID tournamentId) {
    return tournaments.findById(tournamentId).map(this::reportOf);
  }

  private TournamentReport reportOf(TournamentRow row) {
    TournamentSetup setup =
        new TournamentSetup(
            tournaments.participants(row.id()),
            row.seed(),
            new ThinkingFeeRate(row.feeCredits(), row.feeInstructions()));
    return new TournamentReport(
        row.id(),
        setup,
        tournaments.matches(row.id()).stream().map(TournamentMatchRow::match).toList());
  }
}
