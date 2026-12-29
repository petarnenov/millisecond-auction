package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import io.micronaut.json.tree.JsonNode;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
public record ThinkingFeeRequest(JsonNode credits, JsonNode instructions) {

  public ThinkingFeeRate rate() {
    return MatchSetup.thinkingFee(WholeNumber.of(credits), WholeNumber.of(instructions));
  }
}
