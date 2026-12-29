package io.github.petarnenov.millisecondauction.api.domain.tournament;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import java.util.List;
import java.util.UUID;

/** The state of a tournament; the matches are in the order of play. */
public record TournamentReport(
    UUID tournamentId, TournamentSetup setup, List<TournamentMatch> matches) {

  public TournamentReport {
    matches = List.copyOf(matches);
  }

  public TournamentStatus status() {
    boolean running = matches.stream().anyMatch(match -> match.status() == MatchStatus.RUNNING);
    return running ? TournamentStatus.RUNNING : TournamentStatus.FINISHED;
  }
}
