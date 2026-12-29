package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.micronaut.json.tree.JsonNode;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.List;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record StartMatchRequest(
    List<UUID> strategyVersionIds, JsonNode seed, ThinkingFeeRequest thinkingFee) {

  MatchSetup setup() {
    if (thinkingFee == null) {
      throw new InvalidMatchException("the thinking fee is missing");
    }
    return new MatchSetup(strategyVersionIds, WholeNumber.of(seed), thinkingFee.rate());
  }
}
