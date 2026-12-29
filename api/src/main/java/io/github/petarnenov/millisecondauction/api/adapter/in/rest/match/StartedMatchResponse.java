package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;
import java.util.UUID;

@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record StartedMatchResponse(UUID matchId) {}
