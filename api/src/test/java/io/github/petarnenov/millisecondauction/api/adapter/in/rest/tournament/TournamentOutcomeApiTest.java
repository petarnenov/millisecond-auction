package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** A strategy that fails, and matches without a result, in a tournament. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class TournamentOutcomeApiTest {

  @Test
  void playsOnWhenAStrategyThrowsInEveryRoundAndRatesTheOthers() {
    try (var api = TestApi.start(TestDatabase.create())) {
      var matches = new MatchClient(api);
      var client = new TournamentClient(api);
      var throwing = client.saved("thrower", "/strategies/match/throws.js");
      var versions = List.of(matches.versionOf("Greedy"), throwing, matches.versionOf("Sniper"));

      var id = client.start(versions, 7, Fee.NONE);
      var played = TournamentClient.matchesOf(client.awaitEnd(id));

      assertEquals(
          List.of("FINISHED", "FINISHED", "FINISHED"), TournamentClient.each(played, "status"));
      // The first match of the schedule is the throwing strategy against Sniper.
      assertEquals(
          IntStream.rangeClosed(1, 500).boxed().toList(),
          roundsLost(api, matches, (String) played.getFirst().get("matchId")));
      var rated = client.leaderboard();
      assertEquals(3, rated.size());
      for (var entry : rated) {
        assertEquals(
            List.of(id), TournamentClient.each(historyOf(entry), "tournamentId"), entry.toString());
      }
      assertEquals(throwing, rated.getLast().get("versionId"));
    }
  }

  @Test
  void leavesAMatchWithoutAResultOutOfTheRatingsAndPlaysTheLaterOnes() {
    try (var api = TestApi.start(TestDatabase.create())) {
      var matches = new MatchClient(api);
      var client = new TournamentClient(api);
      var stuck = client.saved("uncancellable", "/strategies/match/uncancellable.js");
      var greedy = matches.versionOf("Greedy");
      var miser = matches.versionOf("Miser");

      // The schedule is stuck against Miser, Greedy against stuck, Greedy against Miser.
      var id = client.start(List.of(greedy, stuck, miser), 7, Fee.NONE);
      var report = client.awaitEnd(id);

      var played = TournamentClient.matchesOf(report);
      assertEquals("FINISHED", report.get("status"));
      assertEquals(List.of("VOID", "VOID", "FINISHED"), TournamentClient.each(played, "status"));
      assertEquals(ratingsAfterOneDuel(greedy, miser, played.getLast()), ratings(client));
    }
  }

  private static Map<Object, Object> ratingsAfterOneDuel(
      String first, String second, Map<String, Object> match) {
    var winners = (List<?>) match.get("winners");
    if (winners.size() != 1) {
      return Map.of(first, 1500, second, 1500);
    }
    var firstWon = winners.contains(first);
    return Map.of(first, firstWon ? 1516 : 1484, second, firstWon ? 1484 : 1516);
  }

  private static Map<Object, Object> ratings(TournamentClient client) {
    return client.leaderboard().stream()
        .collect(Collectors.toMap(entry -> entry.get("versionId"), entry -> entry.get("rating")));
  }

  private static List<Object> roundsLost(TestApi api, MatchClient matches, String matchId) {
    return matches.lines(matchId, "").stream()
        .map(api::object)
        .filter(event -> event.get("type").equals("DECISION_FAILED"))
        .map(event -> event.get("round"))
        .toList();
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> historyOf(Map<String, Object> entry) {
    return (List<Map<String, Object>>) entry.get("history");
  }
}
