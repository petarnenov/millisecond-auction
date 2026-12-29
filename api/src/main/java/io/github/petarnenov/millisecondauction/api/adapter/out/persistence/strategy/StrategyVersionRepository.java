package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.strategy;

import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.GenericRepository;
import java.util.Optional;
import java.util.UUID;

/** Offers no update and no delete: a stored version stays as it is. */
@JdbcRepository(dialect = Dialect.POSTGRES)
interface StrategyVersionRepository extends GenericRepository<StrategyVersionRow, UUID> {

  void save(StrategyVersionRow row);

  @Query("SELECT code FROM strategy_versions WHERE id = :versionId")
  Optional<String> codeOf(UUID versionId);

  @Query(
      "SELECT COALESCE(MAX(version_number), 0) FROM strategy_versions WHERE strategy_id = :strategyId")
  int latestNumber(UUID strategyId);

  @Query(
      """
      SELECT v.code FROM strategy_versions v JOIN strategies s ON s.id = v.strategy_id
      WHERE s.name = :name
      ORDER BY v.version_number DESC LIMIT 1
      """)
  Optional<String> latestCode(String name);
}
