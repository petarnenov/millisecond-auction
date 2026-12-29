package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import java.util.UUID;

/** One stored line of an event log. The generated column of the table is not mapped. */
@MappedEntity("match_events")
record MatchEventRow(@Id UUID matchId, long sequence, String line) {}
