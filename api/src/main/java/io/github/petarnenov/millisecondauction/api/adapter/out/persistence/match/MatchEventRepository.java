package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.GenericRepository;
import java.util.List;
import java.util.UUID;

/** Reads only; the log of a match is inserted as one batch and never changed. */
@JdbcRepository(dialect = Dialect.POSTGRES)
interface MatchEventRepository extends GenericRepository<MatchEventRow, UUID> {

  @Query(
      """
      SELECT line FROM match_events
      WHERE match_id = :matchId AND sequence >= :fromSequence
      ORDER BY sequence
      """)
  List<String> lines(UUID matchId, long fromSequence);
}
