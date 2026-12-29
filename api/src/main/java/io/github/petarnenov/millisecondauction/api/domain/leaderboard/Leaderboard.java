package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The ratings that follow from the duels, counted in their order. */
public final class Leaderboard {

  private static final Comparator<LeaderboardEntry> RANKING =
      Comparator.comparingLong(LeaderboardEntry::rating)
          .reversed()
          .thenComparing(entry -> entry.version().name().value())
          .thenComparingInt(entry -> entry.version().versionNumber());

  private Leaderboard() {}

  /** The highest rating first. The duels of one tournament follow each other. */
  public static List<LeaderboardEntry> of(List<RatedDuel> duels) {
    Map<UUID, RatedVersion> versions = new LinkedHashMap<>();
    duels.forEach(duel -> count(duel, versions));
    return versions.values().stream().map(RatedVersion::entry).sorted(RANKING).toList();
  }

  private static void count(RatedDuel duel, Map<UUID, RatedVersion> versions) {
    RatedVersion first = ratedVersion(duel.first(), versions);
    RatedVersion second = ratedVersion(duel.second(), versions);
    Elo.Ratings after =
        Elo.after(new Elo.Ratings(first.rating(), second.rating()), duel.firstScore());
    first.rate(duel.tournamentId(), after.first());
    second.rate(duel.tournamentId(), after.second());
  }

  private static RatedVersion ratedVersion(
      StrategyVersion version, Map<UUID, RatedVersion> versions) {
    return versions.computeIfAbsent(version.versionId(), _ -> new RatedVersion(version));
  }
}
