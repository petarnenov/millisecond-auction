package io.github.petarnenov.millisecondauction.api.domain.match;

import io.github.petarnenov.millisecondauction.engine.standings.BotStanding;
import java.util.List;
import java.util.UUID;

/**
 * The state of a match. The standings are empty unless it is finished. The code hashes name the
 * strategy code of each seat, the first seat first.
 */
public record MatchReport(
    UUID matchId, MatchStatus status, List<Place> standings, List<String> codeHashes) {

  public MatchReport {
    standings = List.copyOf(standings);
    codeHashes = List.copyOf(codeHashes);
  }

  public record Place(BotStanding standing, UUID strategyVersionId) {}
}
