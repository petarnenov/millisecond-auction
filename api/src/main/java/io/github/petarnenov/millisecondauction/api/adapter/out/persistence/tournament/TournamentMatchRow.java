package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentMatch;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.micronaut.core.annotation.Introspected;
import io.micronaut.core.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** A match of a tournament with both seats; their results are empty unless it is finished. */
@Introspected
record TournamentMatchRow(
    UUID matchId,
    MatchStatus status,
    long seed,
    UUID firstVersionId,
    @Nullable Long firstCredits,
    @Nullable Boolean firstBankrupt,
    UUID secondVersionId,
    @Nullable Long secondCredits,
    @Nullable Boolean secondBankrupt) {

  TournamentMatch match() {
    List<UUID> seats = List.of(firstVersionId, secondVersionId);
    return new TournamentMatch(matchId, status, seed, seats, winners(seats));
  }

  private List<UUID> winners(List<UUID> seats) {
    if (status != MatchStatus.FINISHED) {
      return List.of();
    }
    return DuelStandings.of(
            new DuelStandings.StoredSeat(firstCredits, firstBankrupt),
            new DuelStandings.StoredSeat(secondCredits, secondBankrupt))
        .leaders()
        .stream()
        .map(BotId::number)
        .map(seat -> seats.get(seat - 1))
        .toList();
  }
}
