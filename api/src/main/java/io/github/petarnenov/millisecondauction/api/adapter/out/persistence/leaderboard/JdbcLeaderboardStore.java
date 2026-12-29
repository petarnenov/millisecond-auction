package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.leaderboard;

import io.github.petarnenov.millisecondauction.api.application.leaderboard.LeaderboardStore;
import io.github.petarnenov.millisecondauction.api.domain.leaderboard.RatedDuel;
import jakarta.inject.Singleton;
import java.util.List;

@Singleton
final class JdbcLeaderboardStore implements LeaderboardStore {

  private final LeaderboardRepository duels;

  JdbcLeaderboardStore(LeaderboardRepository duels) {
    this.duels = duels;
  }

  @Override
  public List<RatedDuel> scoredDuels() {
    return duels.scoredDuels().stream().map(RatedDuelRow::duel).toList();
  }
}
