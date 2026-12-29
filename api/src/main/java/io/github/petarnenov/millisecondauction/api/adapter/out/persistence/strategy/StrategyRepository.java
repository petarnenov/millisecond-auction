package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.strategy;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.GenericRepository;
import java.util.List;
import java.util.UUID;

@JdbcRepository(dialect = Dialect.POSTGRES)
interface StrategyRepository extends GenericRepository<StrategyRow, UUID> {

  @Query(
      """
      INSERT INTO strategies (id, name, origin) VALUES (:id, :name, :origin)
      ON CONFLICT (name) DO NOTHING
      """)
  void insertUnlessPresent(UUID id, String name, StrategyOrigin origin);

  @Query("SELECT * FROM strategies WHERE name = :name FOR UPDATE")
  StrategyRow lockByName(String name);

  StrategyRow getByName(String name);

  @Query(
      """
      SELECT DISTINCT ON (s.name)
          s.id AS strategy_id, s.name, s.origin, v.id AS version_id, v.version_number
      FROM strategies s JOIN strategy_versions v ON v.strategy_id = s.id
      ORDER BY s.name, v.version_number DESC
      """)
  List<LatestVersionRow> latestVersions();
}
