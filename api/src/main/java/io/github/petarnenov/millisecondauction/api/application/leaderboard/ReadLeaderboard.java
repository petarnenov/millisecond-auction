package io.github.petarnenov.millisecondauction.api.application.leaderboard;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.domain.leaderboard.Leaderboard;
import io.github.petarnenov.millisecondauction.api.domain.leaderboard.LeaderboardEntry;
import jakarta.inject.Singleton;
import java.util.List;

@Singleton
public class ReadLeaderboard {

  private final LeaderboardStore store;

  ReadLeaderboard(LeaderboardStore store) {
    this.store = store;
  }

  @UsesStore
  public List<LeaderboardEntry> read() {
    return Leaderboard.of(store.scoredDuels());
  }
}
