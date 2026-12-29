package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.leaderboard;

import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament.DuelStandings;
import io.github.petarnenov.millisecondauction.api.domain.leaderboard.RatedDuel;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.micronaut.core.annotation.Introspected;
import java.util.UUID;

/** A finished tournament match with both versions and their results. */
@Introspected
record RatedDuelRow(
    UUID tournamentId,
    UUID firstStrategyId,
    String firstName,
    StrategyOrigin firstOrigin,
    UUID firstVersionId,
    int firstVersionNumber,
    long firstCredits,
    boolean firstBankrupt,
    UUID secondStrategyId,
    String secondName,
    StrategyOrigin secondOrigin,
    UUID secondVersionId,
    int secondVersionNumber,
    long secondCredits,
    boolean secondBankrupt) {

  RatedDuel duel() {
    StrategyVersion first =
        new StrategyVersion(
            firstStrategyId,
            new StrategyName(firstName),
            firstOrigin,
            firstVersionId,
            firstVersionNumber);
    StrategyVersion second =
        new StrategyVersion(
            secondStrategyId,
            new StrategyName(secondName),
            secondOrigin,
            secondVersionId,
            secondVersionNumber);
    return new RatedDuel(
        tournamentId,
        first,
        second,
        DuelStandings.of(
            new DuelStandings.StoredSeat(firstCredits, firstBankrupt),
            new DuelStandings.StoredSeat(secondCredits, secondBankrupt)));
  }
}
