package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match.StreamClient.Closed.COMPLETE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * From the moment the last decision of a round is known to the arrival of each of its events at a
 * viewer on the loopback interface, both read from the clock of this JVM.
 */
@Tag("performance")
@Timeout(value = 5, unit = TimeUnit.MINUTES)
class MatchStreamLatencyTest {

  private static final Duration TARGET = Duration.ofMillis(200);
  private static final Pattern ROUND = Pattern.compile("\"round\":(\\d+),");
  private static final int ROUNDS = 500;

  @Test
  void liveEventsArriveWithinTheTarget() {
    try (var stream = StreamApi.start()) {
      // Held until the viewer is there, so that no event waits in the feed for it.
      var matchId = stream.matchHeldAt(1);
      try (var viewer = stream.watch(matchId, "")) {
        viewer.awaitLines(1);
        stream.gate().openAll();
        assertEquals(COMPLETE, viewer.awaitClose());

        var log = stream.restLines(matchId);
        assertEquals(log, viewer.lines());
        var latencies = latencies(viewer.messages(), stream.gate().decidedAt());
        report(latencies);

        long expected = log.stream().filter(line -> roundOf(line) > 0).count();
        assertEquals(expected, latencies.size());
        assertEquals(ROUNDS, stream.gate().decidedAt().size());
        assertTrue(percentile(latencies, 95) < TARGET.toNanos(), "the 95th percentile is too high");
      }
    }
  }

  /** Sorted; the events of round 0 follow no decision and are left out. */
  private static List<Long> latencies(
      List<StreamClient.Message> messages, Map<Integer, Long> decidedAt) {
    var latencies = new ArrayList<Long>();
    for (var message : messages) {
      int round = roundOf(message.text());
      if (round > 0) {
        latencies.add(message.arrivedAt() - decidedAt.get(round));
      }
    }
    Collections.sort(latencies);
    return latencies;
  }

  private static int roundOf(String line) {
    var round = ROUND.matcher(line);
    assertTrue(round.find(), line);
    return Integer.parseInt(round.group(1));
  }

  private static long percentile(List<Long> sorted, int percent) {
    return sorted.get((int) Math.ceil(sorted.size() * percent / 100.0) - 1);
  }

  private static void report(List<Long> sorted) {
    System.out.printf(
        "Live stream latency over loopback: samples=%d median=%.3f ms p95=%.3f ms max=%.3f ms%n",
        sorted.size(),
        millis(percentile(sorted, 50)),
        millis(percentile(sorted, 95)),
        millis(sorted.getLast()));
  }

  private static double millis(long nanos) {
    return nanos / 1_000_000.0;
  }
}
