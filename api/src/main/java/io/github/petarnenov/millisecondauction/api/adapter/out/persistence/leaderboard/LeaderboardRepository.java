package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.leaderboard;

import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.GenericRepository;
import java.util.List;
import java.util.UUID;

@JdbcRepository(dialect = Dialect.POSTGRES)
interface LeaderboardRepository extends GenericRepository<RatedDuelRow, UUID> {

  // One statement, so that the answer comes from one snapshot.
  @Query(
      """
      SELECT t.id AS tournament_id,
          s1.id AS first_strategy_id, s1.name AS first_name, s1.origin AS first_origin,
          v1.id AS first_version_id, v1.version_number AS first_version_number,
          a.credits AS first_credits, a.bankrupt AS first_bankrupt,
          s2.id AS second_strategy_id, s2.name AS second_name, s2.origin AS second_origin,
          v2.id AS second_version_id, v2.version_number AS second_version_number,
          b.credits AS second_credits, b.bankrupt AS second_bankrupt
      FROM tournaments t
      JOIN tournament_matches tm ON tm.tournament_id = t.id
      JOIN matches m ON m.id = tm.match_id AND m.status = 'FINISHED'
      JOIN match_seats a ON a.match_id = m.id AND a.seat = 1
      JOIN strategy_versions v1 ON v1.id = a.strategy_version_id
      JOIN strategies s1 ON s1.id = v1.strategy_id
      JOIN match_seats b ON b.match_id = m.id AND b.seat = 2
      JOIN strategy_versions v2 ON v2.id = b.strategy_version_id
      JOIN strategies s2 ON s2.id = v2.strategy_id
      WHERE NOT EXISTS (
          SELECT 1 FROM tournament_matches om JOIN matches o ON o.id = om.match_id
          WHERE om.tournament_id = t.id AND o.status = 'RUNNING')
      ORDER BY t.number, tm.position
      """)
  List<RatedDuelRow> scoredDuels();
}
