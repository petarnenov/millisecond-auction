package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentReport;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentSetup;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentStatus;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.List;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record TournamentResponse(
    UUID tournamentId,
    TournamentStatus status,
    List<UUID> strategyVersionIds,
    long seed,
    Fee thinkingFee,
    List<TournamentMatchResponse> matches) {

  @Serdeable
  // The generated serializers do not compile under -Werror.
  @SerdeableGenerated(skip = true)
  record Fee(long credits, long instructions) {}

  static TournamentResponse of(TournamentReport report) {
    TournamentSetup setup = report.setup();
    ThinkingFeeRate fee = setup.thinkingFee();
    return new TournamentResponse(
        report.tournamentId(),
        report.status(),
        setup.strategyVersionIds(),
        setup.seed(),
        new Fee(fee.credits(), fee.instructions()),
        report.matches().stream().map(TournamentMatchResponse::of).toList());
  }
}
