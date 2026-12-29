package io.github.petarnenov.millisecondauction.api.application.tournament;

import io.github.petarnenov.millisecondauction.api.application.match.StartMatch;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentSetup;
import jakarta.inject.Singleton;
import java.util.UUID;

/** Stores a tournament and queues its matches, without waiting for their end. */
@Singleton
public class StartTournament {

  private final TournamentRecords records;
  private final StartMatch startMatch;

  StartTournament(TournamentRecords records, StartMatch startMatch) {
    this.records = records;
    this.startMatch = startMatch;
  }

  public UUID start(TournamentSetup setup) {
    // Everything has to be committed before another thread can end a match.
    ScheduledTournament tournament = records.open(setup);
    tournament.matches().forEach(startMatch::queue);
    return tournament.id();
  }
}
