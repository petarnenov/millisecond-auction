package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What the schema of matches refuses, whatever the API asks of it. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchDatabaseTest {

  private static final String FOREIGN_KEY = "23503";
  private static final String DUPLICATE = "23505";
  private static final String CHECK = "23514";

  private static TestDatabase database;

  private final String match = UUID.randomUUID().toString();

  @BeforeAll
  static void migrate() {
    database = TestDatabase.create();
    TestApi.start(database).close();
  }

  @BeforeEach
  void storeAMatchWithTwoEvents() throws SQLException {
    database.execute(
        "INSERT INTO matches VALUES ('"
            + match
            + "', 'FINISHED', 1, 1, 0, 1, 4, 500, 10, 1000, 1, 2, 2, 6, 2, 8, 5, 20)");
    insertEvent(1);
    insertEvent(2);
  }

  @ParameterizedTest
  @CsvSource({"4, " + FOREIGN_KEY, "2, " + DUPLICATE, "0, " + CHECK})
  void refusesASequenceNumberThatDoesNotFollow(long sequence, String state) throws SQLException {
    var refusal = assertThrows(SQLException.class, () -> insertEvent(sequence));

    assertEquals(state, refusal.getSQLState());
    assertEquals(List.of("1", "2"), storedSequences());
  }

  @Test
  void refusesALogThatStartsAboveOne() throws SQLException {
    var other = UUID.randomUUID().toString();
    database.execute(
        "INSERT INTO matches SELECT '"
            + other
            + "', status, engine_version, seed, fee_credits, fee_instructions, cores, rounds,"
            + " virtual_millis_per_slice, starting_credits, reserve_price, rounds_between_jobs,"
            + " size_min, size_max, slack_min, slack_max, reward_min, reward_max"
            + " FROM matches WHERE id = '"
            + match
            + "'");

    var refusal =
        assertThrows(
            SQLException.class,
            () ->
                database.execute(
                    "INSERT INTO match_events (match_id, sequence, line) VALUES ('"
                        + other
                        + "', 2, 'line')"));

    assertEquals(FOREIGN_KEY, refusal.getSQLState());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "UPDATE match_events SET line = 'changed'",
        "UPDATE match_events SET sequence = sequence",
        "DELETE FROM match_events",
        "TRUNCATE match_events",
        "TRUNCATE matches CASCADE"
      })
  void refusesToChangeOrRemoveAStoredEvent(String statement) throws SQLException {
    var all = "SELECT match_id::text || sequence || line FROM match_events ORDER BY 1";
    var before = database.column(all);

    var refusal = assertThrows(SQLException.class, () -> database.execute(statement));

    assertTrue(refusal.getMessage().contains("an event log is append-only"), refusal.getMessage());
    assertEquals(before, database.column(all));
  }

  private void insertEvent(long sequence) throws SQLException {
    database.execute(
        "INSERT INTO match_events (match_id, sequence, line) VALUES ('"
            + match
            + "', "
            + sequence
            + ", 'line')");
  }

  private List<String> storedSequences() throws SQLException {
    var sequences =
        "SELECT sequence::text FROM match_events WHERE match_id = ?::uuid ORDER BY sequence";
    return database.column(sequences, match);
  }
}
