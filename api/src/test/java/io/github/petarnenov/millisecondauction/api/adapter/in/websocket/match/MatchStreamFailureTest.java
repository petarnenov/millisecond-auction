package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.LogCapture;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.error.TcpProxy;
import io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match.StreamClient.Closed;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.micronaut.scheduling.TaskExecutors;
import java.sql.SQLException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** How a viewer is told that it gets no events, or not all: a code and a fixed reason. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchStreamFailureTest {

  private static final int HELD_ROUND = 100;
  private static final Closed INVALID_REQUEST = new Closed(4400, "INVALID_REQUEST");
  private static final Closed NOT_FOUND = new Closed(4404, "NOT_FOUND");
  private static final Closed EVENTS_UNAVAILABLE = new Closed(4409, "EVENTS_UNAVAILABLE");
  private static final Closed STORE_UNAVAILABLE = new Closed(1013, "STORE_UNAVAILABLE");
  private static final Closed INTERNAL_ERROR = new Closed(1011, "INTERNAL_ERROR");

  @Nested
  class RefusedRequests {

    @ParameterizedTest
    @ValueSource(strings = {"not-an-id", "1234", "00000000-0000-0000-0000-00000000000g"})
    void refusesABadMatchId(String matchId) {
      try (var stream = StreamApi.start()) {
        assertRefused(stream, matchId, "", INVALID_REQUEST);
      }
    }

    @Test
    void refusesAFromThatIsNoSequenceNumber() {
      try (var stream = StreamApi.start()) {
        var matchId = stream.playedMatch();
        for (var from : List.of("abc", "", "1.5", "0", "-1", "9223372036854775808")) {
          assertRefused(stream, matchId, "?from=" + from, INVALID_REQUEST);
        }
      }
    }

    @Test
    void refusesAnUnknownMatch() {
      try (var stream = StreamApi.start()) {
        assertRefused(stream, UUID.randomUUID().toString(), "", NOT_FOUND);
      }
    }
  }

  @Nested
  class MatchesWithoutAResult {

    @Test
    void refusesAStoredVoidMatch() {
      try (var stream = StreamApi.start()) {
        var matchId = stream.matchHeldAt(HELD_ROUND);
        stream.gate().fail();
        stream.matches.awaitEnd(matchId);

        assertRefused(stream, matchId, "", EVENTS_UNAVAILABLE);
      }
    }

    @Test
    void endsAViewerOfAMatchThatBecomesVoid() {
      try (var stream = StreamApi.start()) {
        var matchId = stream.matchHeldAt(HELD_ROUND);
        try (var viewer = stream.watch(matchId, "")) {
          viewer.awaitLines(1);

          stream.gate().fail();

          assertEquals(EVENTS_UNAVAILABLE, viewer.awaitClose());
          assertFalse(viewer.lines().getLast().contains("MATCH_ENDED"));
        }
      }
    }

    // The viewer has seen the whole match by then, so only the code tells that it does not count.
    @Test
    void neverConfirmsAResultThatCannotBeStored() throws SQLException {
      try (var stream = StreamApi.start()) {
        stream.database.execute(
            "ALTER TABLE match_events ADD CONSTRAINT refused CHECK (sequence < 100)");
        assertUnconfirmed(stream, "");
      }
    }

    @Test
    void neverConfirmsAResultOfAMatchThatIsNoLongerRunning() throws SQLException {
      try (var stream = StreamApi.start()) {
        assertUnconfirmed(stream, "UPDATE matches SET status = 'VOID'");
      }
    }

    private void assertUnconfirmed(StreamApi stream, String whileHeld) throws SQLException {
      var matchId = stream.matchHeldAt(HELD_ROUND);
      try (var viewer = stream.watch(matchId, "")) {
        viewer.awaitLines(1);
        if (!whileHeld.isEmpty()) {
          stream.database.execute(whileHeld);
        }

        stream.gate().openAll();

        assertEquals(EVENTS_UNAVAILABLE, viewer.awaitClose());
        assertTrue(viewer.lines().getLast().contains("MATCH_ENDED"));
      }
    }
  }

  @Nested
  class BrokenService {

    @Test
    void tellsThatTheStoreCannotBeReached() {
      var database = TestDatabase.create();
      try (var proxy = new TcpProxy(database.host(), database.port())) {
        Map<String, Object> settings = new LinkedHashMap<>(database.settings());
        settings.put(
            "DATABASE_URL", "jdbc:postgresql://" + proxy.address() + "/" + database.name());
        settings.put("datasources.default.connection-timeout", 1000);
        try (var stream = StreamApi.start(database, settings, Map.of())) {
          proxy.cut();

          assertRefused(stream, UUID.randomUUID().toString(), "", STORE_UNAVAILABLE);
          assertRefused(stream, UUID.randomUUID().toString(), "", STORE_UNAVAILABLE);
        }
      }
    }

    @Test
    void keepsTheTextOfAnUnexpectedFailureFromTheViewer() throws SQLException {
      var raw = "could not run SELECT line FROM match_events on db-primary-01.example";
      try (var stream = StreamApi.start()) {
        var matchId = stream.playedMatch();
        stream.database.execute("ALTER TABLE match_events RENAME TO moved_events");
        stream.database.execute(
            "CREATE FUNCTION refuse() RETURNS boolean LANGUAGE plpgsql AS "
                + "'BEGIN RAISE EXCEPTION ''"
                + raw
                + "''; END'");
        stream.database.execute(
            "CREATE VIEW match_events AS SELECT * FROM moved_events WHERE refuse()");

        try (var log = new LogCapture()) {
          assertRefused(stream, matchId, "", INTERNAL_ERROR);

          assertTrue(log.text().contains(raw), "the failure did not carry the raw text");
        }
      }
    }

    // A viewer that gets no thread fails the open handler. The framework then closes the
    // connection with a reason of its own, so only the code is asserted.
    @Test
    void closesAViewerThatCannotBeServed() {
      try (var stream = StreamApi.start()) {
        stream.api.bean(ExecutorService.class, TaskExecutors.VIRTUAL).shutdown();

        try (var log = new LogCapture();
            var viewer = stream.watch(UUID.randomUUID().toString(), "")) {
          assertEquals(INTERNAL_ERROR.code(), viewer.awaitClose().code());
          assertEquals(List.of(), viewer.lines());
          // The framework may close the connection before the error handler has logged.
          awaitLogged(log, "A match stream connection failed");
        }
      }
    }
  }

  /** The codes of the framework; its texts are not part of the contract. */
  @Nested
  class BrokenClients {

    private static final long ABOVE_THE_LARGEST_MESSAGE = 65_537;

    @Test
    void closesAViewerThatSendsAnOversizedMessage() {
      assertClosedBy(true, ABOVE_THE_LARGEST_MESSAGE, 1009);
    }

    @Test
    void closesAViewerThatBreaksTheProtocol() {
      // A client has to mask its frames.
      assertClosedBy(false, 0, 1002);
    }

    private void assertClosedBy(boolean masked, long length, int code) {
      try (var stream = StreamApi.start()) {
        var matchId = stream.matchHeldAt(HELD_ROUND);
        try (var viewer = stream.watchRaw(matchId, "?from=1000000")) {
          ViewerThreads.await(1);

          viewer.sendHeader(RawViewer.TEXT, masked, length);

          assertEquals(code, viewer.awaitCloseCode());
          ViewerThreads.await(0);
        }
        stream.gate().openAll();
      }
    }
  }

  private static void awaitLogged(LogCapture log, String text) {
    var deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
    while (!log.text().contains(text)) {
      assertTrue(System.nanoTime() < deadline, "not logged: " + text);
      LockSupport.parkNanos(Duration.ofMillis(10).toNanos());
    }
  }

  private static void assertRefused(StreamApi stream, String matchId, String query, Closed closed) {
    try (var viewer = stream.watch(matchId, query)) {
      assertEquals(closed, viewer.awaitClose(), matchId + query);
      assertEquals(List.of(), viewer.lines());
    }
  }
}
