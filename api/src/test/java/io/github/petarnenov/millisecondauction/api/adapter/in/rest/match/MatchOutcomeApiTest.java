package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Matches of hostile strategies through HTTP: a lost turn goes on, a safety stop is void. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchOutcomeApiTest {

  private static TestDatabase database;
  private static TestApi api;
  private static MatchClient client;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    client = new MatchClient(api);
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @Test
  void takesEveryTurnOfAnEndlessStrategyAndPlaysTheMatchToItsEnd() {
    var endless = client.saved("endless", "/strategies/match/endless.js");
    var versions = List.of(endless, client.versionOf("Greedy"), client.versionOf("Sniper"));

    var matchId = client.start(versions, 7, Fee.NONE);
    var report = client.awaitEnd(matchId);

    assertEquals("FINISHED", report.get("status"));
    var events = client.eventsOf(matchId);
    var lostTurns =
        events.stream()
            .filter(event -> event.get("type").equals("DECISION_FAILED"))
            .filter(event -> event.get("bot").equals(1))
            .toList();
    assertEquals(
        IntStream.rangeClosed(1, 500).boxed().toList(),
        lostTurns.stream().map(event -> event.get("round")).toList());
    assertEquals(
        List.of("LIMIT_EXCEEDED"),
        lostTurns.stream().map(event -> event.get("reason")).distinct().toList());
    assertTrue(wonLate(events, 2) || wonLate(events, 3), "the opponents stopped winning");
    var last = events.getLast();
    assertEquals(List.of("MATCH_ENDED", 500), List.of(last.get("type"), last.get("round")));
  }

  private static boolean wonLate(List<Map<String, Object>> events, int seat) {
    return events.stream()
        .anyMatch(event ->
            event.get("type").equals("BID_WON")
                && event.get("bot").equals(seat)
                && (int) event.get("round") > 450);
  }

  @Test
  void voidsAMatchAtTheSafetyStopAndPlaysTheWaitingOne() throws SQLException {
    var stuck = client.saved("uncancellable", "/strategies/match/uncancellable.js");
    var greedy = client.versionOf("Greedy");

    var voided = client.start(List.of(stuck, greedy), 1, Fee.NONE);
    var waiting = client.start(List.of(greedy, greedy), 1, Fee.NONE);

    var stuckHash = codeHashOfResource("/strategies/match/uncancellable.js");
    var greedyHash = codeHashOfResource("/strategies/house/greedy.js");
    var voidedHashes = List.of(stuckHash, greedyHash);

    assertEquals(
        reportWithoutResult(voided, "RUNNING", voidedHashes), api.object(client.match(voided)));
    assertEquals(
        reportWithoutResult(waiting, "RUNNING", List.of(greedyHash, greedyHash)),
        api.object(client.match(waiting)));
    for (var matchId : List.of(voided, waiting)) {
      client.assertEventsUnavailable(client.events(matchId, ""));
    }
    assertEquals(reportWithoutResult(voided, "VOID", voidedHashes), client.awaitEnd(voided));
    for (var accepted : List.of("application/json", "application/x-ndjson", "*/*")) {
      var request = api.request("/api/matches/" + voided + "/events").header("Accept", accepted);
      client.assertEventsUnavailable(api.send(request));
    }
    assertNothingStoredOf(voided);
    assertEquals("FINISHED", client.awaitEnd(waiting).get("status"));
  }

  private static String codeHashOfResource(String resource) {
    return MatchClient.codeHashOf(MatchClient.resourceText(resource));
  }

  private static Map<String, Object> reportWithoutResult(
      String matchId, String status, List<String> codeHashes) {
    return Map.of("matchId", matchId, "status", status, "codeHashes", codeHashes);
  }

  private static void assertNothingStoredOf(String matchId) throws SQLException {
    var events = "SELECT count(*)::text FROM match_events WHERE match_id = ?::uuid";
    var standings = "SELECT count(credits)::text FROM match_seats WHERE match_id = ?::uuid";
    assertEquals(List.of("0"), database.column(events, matchId));
    assertEquals(List.of("0"), database.column(standings, matchId));
  }
}
