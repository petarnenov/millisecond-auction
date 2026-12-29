package io.github.petarnenov.millisecondauction.api.domain.strategy;

import java.util.UUID;

/** One immutable version of a strategy, without its code. */
public record StrategyVersion(
    UUID strategyId, StrategyName name, StrategyOrigin origin, UUID versionId, int versionNumber) {}
