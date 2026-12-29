package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import java.util.UUID;

/** A seat of a finished match; the results of an unfinished one are still empty. */
@MappedEntity("match_seats")
record MatchSeatRow(
    @Id UUID matchId, int seat, UUID strategyVersionId, long credits, boolean bankrupt) {}
