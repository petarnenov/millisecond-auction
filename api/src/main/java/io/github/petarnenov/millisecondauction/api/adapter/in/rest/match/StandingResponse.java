package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.github.petarnenov.millisecondauction.engine.standings.BotStanding;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record StandingResponse(int seat, UUID strategyVersionId, long credits, boolean bankrupt) {

  static StandingResponse of(MatchReport.Place place) {
    BotStanding standing = place.standing();
    return new StandingResponse(
        standing.bot().number(),
        place.strategyVersionId(),
        standing.credits(),
        standing.bankrupt());
  }
}
