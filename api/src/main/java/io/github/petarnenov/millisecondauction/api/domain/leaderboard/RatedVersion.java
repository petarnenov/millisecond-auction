package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** The unrounded rating of one version while the duels are counted. */
final class RatedVersion {

  private final StrategyVersion version;
  private final Map<UUID, Double> ratingByTournament = new LinkedHashMap<>();
  private double rating = Elo.START;

  RatedVersion(StrategyVersion version) {
    this.version = version;
  }

  double rating() {
    return rating;
  }

  void rate(UUID tournamentId, double newRating) {
    rating = newRating;
    ratingByTournament.put(tournamentId, newRating);
  }

  LeaderboardEntry entry() {
    return new LeaderboardEntry(
        version,
        StrictMath.round(rating),
        ratingByTournament.entrySet().stream()
            .map(end -> new TournamentRating(end.getKey(), StrictMath.round(end.getValue())))
            .toList());
  }
}
