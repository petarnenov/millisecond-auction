package io.github.petarnenov.millisecondauction.api.adapter.in.rest.strategy;

import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record SaveStrategyRequest(String name, String code) {}
