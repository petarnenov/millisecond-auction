package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** What an end and a new start of the API do to the matches of a database. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchRestartTest {

  private final TestDatabase database = TestDatabase.create();

  @Test
  void voidsTheMatchesLeftUnfinishedAndKeepsTheFinishedOne() throws SQLException {
    String finished;
    byte[] log;
    try (var api = TestApi.start(database)) {
      var client = new MatchClient(api);
      finished =
          client.start(List.of(client.versionOf("Greedy"), client.versionOf("Miser")), 3, Fee.NONE);
      client.awaitEnd(finished);
      log = events(api, finished);
    }
    String running;
    String waiting;
    try (var api = TestApi.start(database)) {
      var client = new MatchClient(api);
      var stuck = client.saved("uncancellable", "/strategies/match/uncancellable.js");
      var greedy = client.versionOf("Greedy");
      running = client.start(List.of(stuck, greedy), 1, Fee.NONE);
      waiting = client.start(List.of(greedy, greedy), 1, Fee.NONE);
      awaitARunner();
    }
    assertEquals("VOID", statusOf(running), "the end of the API did not void the running match");
    assertEquals("RUNNING", statusOf(waiting), "the waiting match was played or ended");
    assertEquals(0, liveChildren(), "a runner outlived the API");

    try (var api = TestApi.start(database)) {
      var client = new MatchClient(api);

      assertEquals("VOID", client.status(running));
      assertEquals("VOID", client.status(waiting));
      client.assertEventsUnavailable(client.events(running, ""));
      client.assertEventsUnavailable(client.events(waiting, ""));
      assertEquals("FINISHED", client.status(finished));
      assertArrayEquals(log, events(api, finished));
    }
    var stored = "SELECT count(*)::text FROM match_events WHERE match_id <> ?::uuid";
    assertEquals(List.of("0"), database.column(stored, finished));
  }

  private static byte[] events(TestApi api, String matchId) {
    var response = api.bytes(api.request("/api/matches/" + matchId + "/events"));
    assertEquals(200, response.statusCode());
    return response.body();
  }

  private String statusOf(String matchId) throws SQLException {
    var status = "SELECT status FROM matches WHERE id = ?::uuid";
    return database.column(status, matchId).getFirst();
  }

  // The runner of the matches starts with the first one, so its process shows that it is played.
  private static void awaitARunner() {
    var deadline = Instant.now().plus(Duration.ofSeconds(30));
    while (liveChildren() == 0) {
      assertTrue(Instant.now().isBefore(deadline), "no match was started");
      Thread.onSpinWait();
    }
  }

  private static long liveChildren() {
    return ProcessHandle.current().children().filter(ProcessHandle::isAlive).count();
  }
}
