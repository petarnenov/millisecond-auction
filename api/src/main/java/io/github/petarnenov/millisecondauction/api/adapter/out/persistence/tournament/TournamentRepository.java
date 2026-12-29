package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament;

import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.GenericRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@JdbcRepository(dialect = Dialect.POSTGRES)
interface TournamentRepository extends GenericRepository<TournamentRow, UUID> {

  void save(TournamentRow row);

  Optional<TournamentRow> findById(UUID id);

  @Query(
      """
      INSERT INTO tournament_participants (tournament_id, place, strategy_version_id)
      VALUES (:tournamentId, :place, :strategyVersionId)
      """)
  void insertParticipant(UUID tournamentId, int place, UUID strategyVersionId);

  @Query(
      """
      INSERT INTO tournament_matches (tournament_id, position, match_id)
      VALUES (:tournamentId, :position, :matchId)
      """)
  void insertMatch(UUID tournamentId, int position, UUID matchId);

  @Query(
      """
      SELECT strategy_version_id FROM tournament_participants
      WHERE tournament_id = :tournamentId
      ORDER BY place
      """)
  List<UUID> participants(UUID tournamentId);

  @Query(
      """
      SELECT m.id AS match_id, m.status, m.seed,
          a.strategy_version_id AS first_version_id,
          a.credits AS first_credits, a.bankrupt AS first_bankrupt,
          b.strategy_version_id AS second_version_id,
          b.credits AS second_credits, b.bankrupt AS second_bankrupt
      FROM tournament_matches t
      JOIN matches m ON m.id = t.match_id
      JOIN match_seats a ON a.match_id = m.id AND a.seat = 1
      JOIN match_seats b ON b.match_id = m.id AND b.seat = 2
      WHERE t.tournament_id = :tournamentId
      ORDER BY t.position
      """)
  List<TournamentMatchRow> matches(UUID tournamentId);
}
