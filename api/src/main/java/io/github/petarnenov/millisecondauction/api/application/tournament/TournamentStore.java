package io.github.petarnenov.millisecondauction.api.application.tournament;

import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentReport;
import java.util.Optional;
import java.util.UUID;

/** Keeps tournaments. Their matches are stored as matches before the tournament is. */
public interface TournamentStore {

  void insert(ScheduledTournament tournament);

  Optional<TournamentReport> find(UUID tournamentId);
}
