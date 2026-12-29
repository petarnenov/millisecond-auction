package io.github.petarnenov.millisecondauction.api.application.tournament;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentReport;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;
import java.util.UUID;

@Singleton
public class FindTournament {

  private final TournamentStore tournaments;

  FindTournament(TournamentStore tournaments) {
    this.tournaments = tournaments;
  }

  @UsesStore
  @Transactional
  public TournamentReport find(UUID tournamentId) {
    return tournaments.find(tournamentId).orElseThrow(UnknownTournamentException::new);
  }
}
