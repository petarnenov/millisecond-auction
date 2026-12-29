package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.GenericRepository;
import java.util.Optional;
import java.util.UUID;

@JdbcRepository(dialect = Dialect.POSTGRES)
interface MatchRepository extends GenericRepository<MatchRow, UUID> {

  void save(MatchRow row);

  Optional<MatchRow> findById(UUID id);

  @Query("UPDATE matches SET status = 'FINISHED' WHERE id = :id AND status = 'RUNNING'")
  long updateToFinished(UUID id);

  @Query("UPDATE matches SET status = 'VOID' WHERE id = :id AND status = 'RUNNING'")
  long updateToVoid(UUID id);

  @Query("UPDATE matches SET status = 'VOID' WHERE status = 'RUNNING'")
  long updateEveryRunningToVoid();
}
