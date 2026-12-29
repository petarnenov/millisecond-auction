package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match.StreamClient.Closed.COMPLETE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** A viewer that loses its connection in the middle of a match misses and repeats nothing. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchStreamReconnectTest {

  private static final int HELD_ROUND = 100;
  private static final int RECEIVED_BEFORE_THE_DROP = 200;

  @Test
  void resumesARunningMatchWithEveryEventExactlyOnceAndInOrder() {
    try (var stream = StreamApi.start()) {
      int played = linesBeforeTheHeldRound(stream);
      var matchId = stream.matchHeldAt(HELD_ROUND);
      var received = new ArrayList<String>();
      try (var viewer = stream.watch(matchId, "")) {
        received.addAll(viewer.awaitLines(RECEIVED_BEFORE_THE_DROP));
        viewer.drop();
      }

      try (var again = stream.watch(matchId, "?from=" + (received.size() + 1))) {
        // The gate is still closed: only the live feed can give these.
        again.awaitLines(played - received.size());
        assertEquals("RUNNING", stream.matches.status(matchId));
        assertTrue(again.isOpen());
        stream.gate().openAll();
        assertEquals(COMPLETE, again.awaitClose());
        received.addAll(again.lines());
      }

      var whole = stream.restLines(matchId);
      assertTrue(whole.size() > played, "the match had nothing left to play");
      assertEquals(whole, received);
    }
  }

  /** Counted in an earlier match of the same seed, which has the same events. */
  private static int linesBeforeTheHeldRound(StreamApi stream) {
    List<String> earlier = stream.restLines(stream.playedMatch());
    var heldRound = "\"round\":" + HELD_ROUND + ",";
    int lines = 0;
    while (!earlier.get(lines).contains(heldRound)) {
      lines++;
    }
    assertTrue(lines > RECEIVED_BEFORE_THE_DROP, "too few events before the held round");
    return lines;
  }
}
