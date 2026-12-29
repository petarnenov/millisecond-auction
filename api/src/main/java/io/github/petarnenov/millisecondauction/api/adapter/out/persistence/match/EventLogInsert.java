package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import io.micronaut.data.jdbc.runtime.JdbcOperations;
import jakarta.inject.Singleton;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

/** Stores the lines of a log as the engine serializes them, in one batch in sequence order. */
@Singleton
class EventLogInsert {

  private static final String INSERT =
      "INSERT INTO match_events (match_id, sequence, line) VALUES (?, ?, ?)";

  private final JdbcOperations jdbc;

  EventLogInsert(JdbcOperations jdbc) {
    this.jdbc = jdbc;
  }

  void insert(EventLog log) {
    String[] lines = linesOf(new EventLogSerializer().serialize(log), log.events().size());
    jdbc.prepareStatement(INSERT, statement -> insertAll(statement, log.match().value(), lines));
  }

  static String[] linesOf(byte[] serialized, int eventCount) {
    // Every line ends with LF, and split drops the empty text after the last one.
    String[] lines = new String(serialized, StandardCharsets.UTF_8).split("\n");
    if (lines.length != eventCount) {
      throw new IllegalStateException("the log does not have one line for each event");
    }
    return lines;
  }

  private static int[] insertAll(PreparedStatement statement, UUID matchId, String[] lines)
      throws SQLException {
    for (int index = 0; index < lines.length; index++) {
      statement.setObject(1, matchId);
      statement.setLong(2, index + 1L);
      statement.setString(3, lines[index]);
      statement.addBatch();
    }
    return statement.executeBatch();
  }
}
