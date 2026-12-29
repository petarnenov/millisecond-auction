package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.List;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record MatchResponse(
    UUID matchId, MatchStatus status, List<StandingResponse> standings, List<String> codeHashes) {

  static MatchResponse of(MatchReport report) {
    List<StandingResponse> standings =
        report.standings().stream().map(StandingResponse::of).toList();
    return new MatchResponse(report.matchId(), report.status(), standings, report.codeHashes());
  }
}
