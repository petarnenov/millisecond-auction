package io.github.petarnenov.millisecondauction.api.adapter.in.rest.leaderboard;

import io.github.petarnenov.millisecondauction.api.domain.leaderboard.LeaderboardEntry;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.List;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record LeaderboardEntryResponse(
    UUID strategyId,
    String name,
    StrategyOrigin origin,
    UUID versionId,
    int versionNumber,
    long rating,
    List<TournamentRatingResponse> history) {

  static LeaderboardEntryResponse of(LeaderboardEntry entry) {
    StrategyVersion version = entry.version();
    return new LeaderboardEntryResponse(
        version.strategyId(),
        version.name().value(),
        version.origin(),
        version.versionId(),
        version.versionNumber(),
        entry.rating(),
        entry.history().stream().map(TournamentRatingResponse::of).toList());
  }
}
