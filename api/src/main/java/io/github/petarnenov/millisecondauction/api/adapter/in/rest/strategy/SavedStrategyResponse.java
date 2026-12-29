package io.github.petarnenov.millisecondauction.api.adapter.in.rest.strategy;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record SavedStrategyResponse(UUID strategyId, UUID versionId, int versionNumber) {

  static SavedStrategyResponse of(StrategyVersion version) {
    return new SavedStrategyResponse(
        version.strategyId(), version.versionId(), version.versionNumber());
  }
}
