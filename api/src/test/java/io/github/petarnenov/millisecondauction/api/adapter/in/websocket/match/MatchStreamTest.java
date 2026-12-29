package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match.StreamClient.Closed.COMPLETE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What viewers receive of running and of finished matches. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchStreamTest {

  private static final int HELD_ROUND = 100;

  private static StreamApi stream;
  private static String finished;
  private static List<String> log;

  @BeforeAll
  static void playAMatch() {
    stream = StreamApi.start();
    finished = stream.playedMatch();
    log = stream.restLines(finished);
  }

  @AfterAll
  static void stop() {
    stream.close();
  }

  @AfterEach
  void openTheGate() {
    stream.gate().openAll();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "?from=1"})
  void sendsAFinishedMatchFromItsStartAndCloses(String query) {
    try (var viewer = stream.watch(finished, query)) {
      assertEquals(COMPLETE, viewer.awaitClose());
      assertEquals(log, viewer.lines());
      assertTrue(viewer.lines().getLast().contains("\"type\":\"MATCH_ENDED\""));
    }
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.5, 1})
  void sendsAFinishedMatchFromASequenceNumberOn(double position) {
    int from = (int) (position * log.size());

    try (var viewer = stream.watch(finished, "?from=" + from)) {
      assertEquals(COMPLETE, viewer.awaitClose());
      assertEquals(log.subList(from - 1, log.size()), viewer.lines());
    }
  }

  @ParameterizedTest
  @ValueSource(longs = {1_000_000, Long.MAX_VALUE})
  void closesAtOnceBeyondTheEndOfAFinishedMatch(long from) {
    try (var viewer = stream.watch(finished, "?from=" + from)) {
      assertEquals(COMPLETE, viewer.awaitClose());
      assertEquals(List.of(), viewer.lines());
    }
  }

  @Test
  void sendsALateJoinerWhatWasPlayedAndThenWhatFollows() {
    var matchId = stream.matchHeldAt(HELD_ROUND);
    int played = linesBeforeTheHeldRound();

    try (var viewer = stream.watch(matchId, "")) {
      var missed = viewer.awaitLines(played);
      assertEquals("RUNNING", stream.matches.status(matchId));
      stream.gate().openAll();

      assertEquals(COMPLETE, viewer.awaitClose());
      var whole = stream.restLines(matchId);
      assertEquals(whole.subList(0, played), missed);
      assertEquals(whole, viewer.lines());
      assertTrue(whole.getLast().contains("\"type\":\"MATCH_ENDED\""));
    }
  }

  @Test
  void sendsEveryViewerItsOwnPartOfARunningMatch() {
    var matchId = stream.matchHeldAt(HELD_ROUND);
    int from = linesBeforeTheHeldRound() / 2;

    try (var first = stream.watch(matchId, "");
        var second = stream.watch(matchId, "");
        var third = stream.watch(matchId, "?from=" + from)) {
      stream.gate().openAll();

      assertEquals(COMPLETE, first.awaitClose());
      assertEquals(COMPLETE, second.awaitClose());
      assertEquals(COMPLETE, third.awaitClose());
      var whole = stream.restLines(matchId);
      assertEquals(whole, first.lines());
      assertEquals(whole, second.lines());
      assertEquals(whole.subList(from - 1, whole.size()), third.lines());
    }
  }

  @Test
  void waitsForTheAskedEventOfARunningMatch() {
    var matchId = stream.matchHeldAt(HELD_ROUND);
    int from = linesBeforeTheHeldRound() + 500;

    try (var viewer = stream.watch(matchId, "?from=" + from)) {
      ViewerThreads.await(1);
      assertTrue(viewer.isOpen());
      assertEquals(List.of(), viewer.lines());
      stream.gate().openAll();

      assertEquals(COMPLETE, viewer.awaitClose());
      var whole = stream.restLines(matchId);
      assertEquals(whole.subList(from - 1, whole.size()), viewer.lines());
    }
  }

  @Test
  void closesAViewerAheadOfTheEndWhenTheRunningMatchEnds() {
    var matchId = stream.matchHeldAt(HELD_ROUND);

    try (var viewer = stream.watch(matchId, "?from=1000000")) {
      ViewerThreads.await(1);
      assertTrue(viewer.isOpen());
      stream.gate().openAll();

      assertEquals(COMPLETE, viewer.awaitClose());
      assertEquals(List.of(), viewer.lines());
    }
  }

  @Test
  void ignoresWhatAViewerSays() {
    var matchId = stream.matchHeldAt(HELD_ROUND);

    try (var viewer = stream.watch(matchId, "")) {
      viewer.send("{\"from\":999}");
      stream.gate().openAll();

      assertEquals(COMPLETE, viewer.awaitClose());
      assertEquals(stream.restLines(matchId), viewer.lines());
    }
  }

  @Test
  void sendsNoCodeHashWithTheEventsOfARunningMatch() {
    var matchId = stream.matchHeldAt(HELD_ROUND);
    var report = stream.api.object(stream.api.get("/api/matches/" + matchId));
    var hashes = (List<?>) report.get("codeHashes");
    assertEquals(4, hashes.size());

    try (var viewer = stream.watch(matchId, "")) {
      stream.gate().openAll();

      assertEquals(COMPLETE, viewer.awaitClose());
      var events = String.join(" ", viewer.lines());
      assertTrue(events.contains("\"type\":\"MATCH_ENDED\""));
      assertFalse(events.contains("codeHashes"));
      hashes.forEach(hash -> assertFalse(events.contains(hash.toString())));
    }
  }

  /** The same seed gives the same events, so the finished match shows how many are played. */
  private static int linesBeforeTheHeldRound() {
    var heldRound = "\"round\":" + HELD_ROUND + ",";
    int lines = 0;
    while (!log.get(lines).contains(heldRound)) {
      lines++;
    }
    return lines;
  }
}
