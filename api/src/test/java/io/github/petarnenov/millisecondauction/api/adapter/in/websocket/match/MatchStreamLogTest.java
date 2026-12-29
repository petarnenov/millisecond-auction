package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.LogCapture;
import io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match.StreamClient.Closed;
import io.github.petarnenov.millisecondauction.api.application.live.LiveMatches;
import io.micronaut.websocket.CloseReason;
import io.micronaut.websocket.WebSocketSession;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** What the stream logs when a connection ends in a failure, and how the connection is closed. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchStreamLogTest {

  private static final String STREAM_LOGGERS =
      "logger.levels." + MatchStreamSender.class.getPackageName();
  private static final String CONNECTION_FAILED = "A match stream connection failed";

  // The read waits for a table lock, so closing the connection is what ends it.
  @Test
  void reportsNoErrorWhenAViewerLeavesWhileTheStoredLogIsRead() throws SQLException {
    // The debug line shows that the read did fail, so that the missing error means something.
    try (var stream = StreamApi.start(Map.of(STREAM_LOGGERS, "DEBUG"))) {
      var matchId = stream.playedMatch();
      var expected = stream.restLines(matchId);
      awaitNoLiveFeed(stream, matchId);

      try (var log = new LogCapture()) {
        try (var lock = stream.database.connect();
            var statement = lock.createStatement()) {
          lock.setAutoCommit(false);
          statement.execute("LOCK TABLE match_events IN ACCESS EXCLUSIVE MODE");
          try (var viewer = stream.watch(matchId, "")) {
            awaitReadBlocked(stream);

            viewer.drop();

            ViewerThreads.await(0);
          }
          lock.rollback();
        }

        assertTrue(log.text().contains("A viewer left before its stream ended"), log.text());
        assertFalse(log.text().contains("A match stream failed"), log.text());
      }
      try (var next = stream.watch(matchId, "")) {
        assertEquals(Closed.COMPLETE, next.awaitClose());
        assertEquals(expected, next.lines());
      }
    }
  }

  @Test
  void closesALostConnectionWithoutAWarning() {
    try (var log = new LogCapture()) {
      var closedWith = failConnection(new IOException("Connection reset by peer"));

      assertEquals(List.of(1011), closedWith);
      assertFalse(log.text().contains(CONNECTION_FAILED), log.text());
    }
  }

  @Test
  void warnsAboutAnyOtherConnectionFailure() {
    try (var log = new LogCapture()) {
      var closedWith = failConnection(new IllegalStateException("broken handler"));

      assertEquals(List.of(1011), closedWith);
      assertTrue(log.text().contains(CONNECTION_FAILED), log.text());
    }
  }

  /** The close codes that the error handler sends for this failure. */
  private static List<Integer> failConnection(Throwable failure) {
    List<Integer> codes = new ArrayList<>();
    var session =
        (WebSocketSession)
            Proxy.newProxyInstance(
                WebSocketSession.class.getClassLoader(),
                new Class<?>[] {WebSocketSession.class},
                (proxy, method, arguments) -> {
                  if (method.getName().equals("close") && arguments != null) {
                    codes.add(((CloseReason) arguments[0]).getCode());
                    return null;
                  }
                  throw new UnsupportedOperationException(method.getName());
                });
    // The error handler needs neither the sender nor the viewer threads.
    new MatchStreamEndpoint(null, null).fail(session, failure);
    return codes;
  }

  // A match is stored before its feed is gone, and a viewer of the feed reads no store.
  private static void awaitNoLiveFeed(StreamApi stream, String matchId) {
    var feeds = stream.api.bean(LiveMatches.class);
    await("the feed stays", () -> feeds.find(UUID.fromString(matchId)).isEmpty());
  }

  private static void awaitReadBlocked(StreamApi stream) {
    await(
        "no read waits for the lock",
        () -> {
          try {
            return !stream
                .database
                .column(
                    "SELECT pid FROM pg_locks WHERE NOT granted AND database = "
                        + "(SELECT oid FROM pg_database WHERE datname = current_database()) "
                        + "AND relation = 'match_events'::regclass")
                .isEmpty();
          } catch (SQLException failure) {
            throw new IllegalStateException("the locks cannot be read", failure);
          }
        });
  }

  private static void await(String otherwise, BooleanSupplier condition) {
    var deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
    while (!condition.getAsBoolean()) {
      assertTrue(System.nanoTime() < deadline, otherwise);
      LockSupport.parkNanos(Duration.ofMillis(10).toNanos());
    }
  }
}
