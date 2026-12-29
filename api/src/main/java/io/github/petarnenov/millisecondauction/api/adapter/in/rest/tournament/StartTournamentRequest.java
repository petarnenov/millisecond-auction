package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.ThinkingFeeRequest;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.WholeNumber;
import io.github.petarnenov.millisecondauction.api.domain.tournament.InvalidTournamentException;
import io.github.petarnenov.millisecondauction.api.domain.tournament.TournamentSetup;
import io.micronaut.json.tree.JsonNode;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.List;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record StartTournamentRequest(
    List<UUID> strategyVersionIds, JsonNode seed, ThinkingFeeRequest thinkingFee) {

  TournamentSetup setup() {
    if (thinkingFee == null) {
      throw new InvalidTournamentException("the thinking fee is missing");
    }
    return new TournamentSetup(strategyVersionIds, WholeNumber.of(seed), thinkingFee.rate());
  }
}
