package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.strategy;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import java.util.UUID;

@MappedEntity("strategies")
record StrategyRow(@Id UUID id, String name, StrategyOrigin origin) {}
