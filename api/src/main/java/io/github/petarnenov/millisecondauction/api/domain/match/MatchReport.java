package io.github.petarnenov.millisecondauction.api.domain.match;

import io.github.petarnenov.millisecondauction.engine.standings.BotStanding;
import java.util.List;
import java.util.UUID;

/** The state of a match. The standings are empty unless it is finished. */
public record MatchReport(UUID matchId, MatchStatus status, List<Place> standings) {

  public MatchReport {
    standings = List.copyOf(standings);
  }

  public record Place(BotStanding standing, UUID strategyVersionId) {}
}
