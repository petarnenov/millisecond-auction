package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.GenericRepository;
import java.util.List;
import java.util.UUID;

@JdbcRepository(dialect = Dialect.POSTGRES)
interface MatchSeatRepository extends GenericRepository<MatchSeatRow, UUID> {

  @Query(
      """
      INSERT INTO match_seats (match_id, seat, strategy_version_id)
      VALUES (:matchId, :seat, :strategyVersionId)
      """)
  void insert(UUID matchId, int seat, UUID strategyVersionId);

  @Query(
      """
      UPDATE match_seats SET credits = :credits, bankrupt = :bankrupt
      WHERE match_id = :matchId AND seat = :seat
      """)
  void updateStanding(UUID matchId, int seat, long credits, boolean bankrupt);

  List<MatchSeatRow> findByMatchId(UUID matchId);
}
