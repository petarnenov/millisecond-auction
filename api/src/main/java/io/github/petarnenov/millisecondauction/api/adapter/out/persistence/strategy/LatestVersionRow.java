package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.strategy;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.micronaut.core.annotation.Introspected;
import java.util.UUID;

/** A strategy joined with its latest version, without the code. */
@Introspected
record LatestVersionRow(
    UUID strategyId, String name, StrategyOrigin origin, UUID versionId, int versionNumber) {

  StrategyVersion version() {
    return new StrategyVersion(
        strategyId, new StrategyName(name), origin, versionId, versionNumber);
  }
}
