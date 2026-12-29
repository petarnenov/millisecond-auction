package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The migration of the tournaments, and what their schema refuses. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class TournamentDatabaseTest {

  private static final String DUPLICATE = "23505";
  private static final String MIGRATIONS =
      "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank";

  private static TestDatabase database;
  private static List<String> versions;
  private static StoredTournaments.Stored stored;

  @BeforeAll
  static void migrateAnEmptyDatabase() throws SQLException {
    database = TestDatabase.create();
    try (var api = TestApi.start(database)) {
      versions = new MatchClient(api).houseVersions();
    }
    stored =
        new StoredTournaments(database)
            .add(
                new StoredTournaments.Duel(
                    versions.get(0), versions.get(1), StoredTournaments.Result.FIRST_WINS));
  }

  @Test
  void migratesAnEmptyDatabase() throws SQLException {
    assertEquals(List.of("1", "2", "3"), database.column(MIGRATIONS));
  }

  @Test
  void refusesAParticipantTwiceInOneTournament() {
    var refusal =
        assertThrows(
            SQLException.class,
            () ->
                database.execute(
                    "INSERT INTO tournament_participants VALUES ('"
                        + stored.tournamentId()
                        + "', 3, '"
                        + versions.get(0)
                        + "')"));

    assertEquals(DUPLICATE, refusal.getSQLState());
  }

  @Test
  void refusesOneMatchInTwoTournaments() throws SQLException {
    var other = UUID.randomUUID().toString();
    database.execute(
        "INSERT INTO tournaments (id, seed, fee_credits, fee_instructions) VALUES ('"
            + other
            + "', 1, 0, 1)");

    var refusal =
        assertThrows(
            SQLException.class,
            () ->
                database.execute(
                    "INSERT INTO tournament_matches VALUES ('"
                        + other
                        + "', 1, '"
                        + stored.matchIds().getFirst()
                        + "')"));

    assertEquals(DUPLICATE, refusal.getSQLState());
  }

  @Test
  void addsTheTournamentsToADatabaseThatHoldsMatches() throws SQLException {
    var old = TestDatabase.create();
    String matchId;
    try (var api = TestApi.start(old)) {
      var client = new MatchClient(api);
      matchId = client.start(client.houseVersions().subList(0, 2), 3, Fee.NONE);
      client.awaitEnd(matchId);
    }
    // Back to the schema of V2, with the data of V2.
    old.execute("DROP TABLE tournament_matches, tournament_participants, tournaments");
    old.execute("DELETE FROM flyway_schema_history WHERE version = '3'");
    var rows =
        "SELECT concat_ws(' ', m::text, s::text) FROM matches m JOIN match_seats s"
            + " ON s.match_id = m.id ORDER BY s.seat";
    var events = "SELECT line FROM match_events ORDER BY sequence";
    var rowsBefore = old.column(rows);
    var eventsBefore = old.column(events);

    try (var api = TestApi.start(old)) {
      assertEquals("FINISHED", new MatchClient(api).status(matchId));
    }

    assertEquals(List.of("1", "2", "3"), old.column(MIGRATIONS));
    assertEquals(rowsBefore, old.column(rows));
    assertEquals(eventsBefore, old.column(events));
    assertEquals(List.of("0"), old.column("SELECT count(*)::text FROM tournaments"));
  }
}
