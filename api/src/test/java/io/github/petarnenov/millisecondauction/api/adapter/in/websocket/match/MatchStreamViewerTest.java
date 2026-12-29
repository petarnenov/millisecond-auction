package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match.StreamClient.Closed.COMPLETE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** What a viewer costs: a thread of its own, which ends with its connection. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchStreamViewerTest {

  private static final int HELD_ROUND = 2;
  private static final String BEYOND_THE_END = "?from=1000000";

  @BeforeEach
  void noViewerIsLeft() {
    ViewerThreads.await(0);
  }

  @Test
  void aViewerThatDoesNotReadDelaysNeitherTheMatchNorAnotherViewer() {
    try (var stream = StreamApi.start()) {
      var matchId = stream.matchHeldAt(HELD_ROUND);
      var slow = stream.watchRaw(matchId, "");
      try (var fast = stream.watch(matchId, "")) {
        ViewerThreads.await(2);

        stream.gate().openAll();

        assertEquals(COMPLETE, fast.awaitClose());
        stream.matches.awaitEnd(matchId);
        assertEquals("FINISHED", stream.matches.status(matchId));
        assertEquals(stream.restLines(matchId), fast.lines());
        // The slow viewer is still being sent to, so its connection is full.
        ViewerThreads.await(1);
        slow.close();
        ViewerThreads.await(0);
      }
    }
  }

  @Test
  void aClosedConnectionFreesTheThreadThatWaitsForAQueuedMatch() {
    try (var stream = StreamApi.start()) {
      stream.matchHeldAt(HELD_ROUND);
      var queued = stream.startMatch();
      try (var viewer = stream.watch(queued, "")) {
        ViewerThreads.await(1);

        viewer.drop();

        ViewerThreads.await(0);
        assertEquals("RUNNING", stream.matches.status(queued));
      }
      stream.gate().openAll();
    }
  }

  @Test
  void aStopOfTheServerEndsTheConnectionsAndTheirThreads() {
    var stream = StreamApi.start();
    var running = stream.matchHeldAt(HELD_ROUND);
    var queued = stream.startMatch();
    try (var ofRunning = stream.watch(running, "");
        var ofQueued = stream.watch(queued, "")) {
      ViewerThreads.await(2);

      stream.close();

      // No close code is promised; only that no result is confirmed.
      assertNotEquals(COMPLETE, ofRunning.awaitClose());
      assertNotEquals(COMPLETE, ofQueued.awaitClose());
      ViewerThreads.await(0);
    }
  }

  @Test
  void anIdleViewerIsClosedWhileEventsStillFlow() {
    try (var stream = StreamApi.start(Map.of("micronaut.server.read-idle-timeout", "2s"))) {
      var matchId = stream.matchHeldAt(HELD_ROUND);
      try (var viewer = stream.watch(matchId, "")) {
        int round = HELD_ROUND;
        var deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        int beforeTheLastRounds = 0;
        while (viewer.isOpen()) {
          assertTrue(System.nanoTime() < deadline, "the idle viewer was not closed");
          beforeTheLastRounds = viewer.lines().size();
          stream.gate().closeAt(++round);
          stream.gate().awaitHeld(round);
          // The pace of the match, so that events flow for longer than the timeout.
          LockSupport.parkNanos(Duration.ofMillis(100).toNanos());
        }

        assertEquals(1001, viewer.awaitClose().code());
        assertTrue(beforeTheLastRounds > 50, "no events flowed before the close");
        assertEquals("RUNNING", stream.matches.status(matchId));
      }
      stream.gate().openAll();
    }
  }
}
