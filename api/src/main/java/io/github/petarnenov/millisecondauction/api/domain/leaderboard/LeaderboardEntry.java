package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import java.util.List;

/** A rated version; the rating is rounded and the history has the oldest tournament first. */
public record LeaderboardEntry(
    StrategyVersion version, long rating, List<TournamentRating> history) {

  public LeaderboardEntry {
    history = List.copyOf(history);
  }
}
