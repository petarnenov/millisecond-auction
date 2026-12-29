package io.github.petarnenov.millisecondauction.api.application.tournament;

import io.github.petarnenov.millisecondauction.api.application.match.ScheduledMatch;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentSetup;
import java.util.List;
import java.util.UUID;

/** A tournament with its matches in the order of play. */
public record ScheduledTournament(UUID id, TournamentSetup setup, List<ScheduledMatch> matches) {

  public ScheduledTournament {
    matches = List.copyOf(matches);
  }
}
