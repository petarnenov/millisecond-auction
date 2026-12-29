package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentMatch;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.List;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record TournamentMatchResponse(
    UUID matchId,
    MatchStatus status,
    long seed,
    List<UUID> strategyVersionIds,
    // An empty list would be left out of the answer.
    @JsonInclude(JsonInclude.Include.ALWAYS) List<UUID> winners) {

  static TournamentMatchResponse of(TournamentMatch match) {
    return new TournamentMatchResponse(
        match.matchId(), match.status(), match.seed(), match.strategyVersionIds(), match.winners());
  }
}
