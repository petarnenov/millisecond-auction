package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import io.micronaut.json.tree.JsonNode;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record ThinkingFeeRequest(JsonNode credits, JsonNode instructions) {

  ThinkingFeeRate rate() {
    return MatchSetup.thinkingFee(WholeNumber.of(credits), WholeNumber.of(instructions));
  }
}
