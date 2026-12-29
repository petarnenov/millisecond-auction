package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament;

import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import java.util.UUID;

/** The choices of a tournament. The database gives its number, which is not mapped. */
@MappedEntity("tournaments")
record TournamentRow(@Id UUID id, long seed, long feeCredits, long feeInstructions) {}
