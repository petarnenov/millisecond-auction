package io.github.petarnenov.millisecondauction.api.adapter.in.rest.strategy;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record StrategyResponse(
    UUID strategyId, String name, StrategyOrigin origin, UUID versionId, int versionNumber) {

  static StrategyResponse of(StrategyVersion version) {
    return new StrategyResponse(
        version.strategyId(),
        version.name().value(),
        version.origin(),
        version.versionId(),
        version.versionNumber());
  }
}
