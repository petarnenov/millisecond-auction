package io.github.petarnenov.millisecondauction.api.domain.tournament;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import java.util.List;
import java.util.UUID;

/**
 * One duel of a tournament; the versions are in seat order. The winners are empty unless the match
 * is finished.
 */
public record TournamentMatch(
    UUID matchId,
    MatchStatus status,
    long seed,
    List<UUID> strategyVersionIds,
    List<UUID> winners) {

  public TournamentMatch {
    strategyVersionIds = List.copyOf(strategyVersionIds);
    winners = List.copyOf(winners);
  }
}
