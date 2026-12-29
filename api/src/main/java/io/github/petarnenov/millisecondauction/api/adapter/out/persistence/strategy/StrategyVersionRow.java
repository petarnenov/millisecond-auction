package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.strategy;

import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import java.util.UUID;

@MappedEntity("strategy_versions")
record StrategyVersionRow(@Id UUID id, UUID strategyId, int versionNumber, String code) {}
