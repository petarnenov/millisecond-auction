package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** What an end and a new start of the API do to a running tournament. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class TournamentRestartTest {

  private final TestDatabase database = TestDatabase.create();

  @Test
  void ratesTheFinishedMatchesAndVoidsTheRest() {
    String id;
    List<String> finishedPair;
    try (var api = TestApi.start(database)) {
      var matches = new MatchClient(api);
      var client = new TournamentClient(api);
      var stuck = client.saved("uncancellable", "/strategies/match/uncancellable.js");
      finishedPair = List.of(matches.versionOf("Greedy"), matches.versionOf("Miser"));

      // Greedy against Miser is played first, then the two matches of the stuck strategy.
      id = client.start(List.of(stuck, finishedPair.get(0), finishedPair.get(1)), 7, Fee.NONE);

      awaitTheFirstMatch(client, id);
      assertEquals("RUNNING", client.report(id).get("status"));
    }

    try (var api = TestApi.start(database)) {
      var client = new TournamentClient(api);

      var report = client.report(id);
      var played = TournamentClient.matchesOf(report);
      assertEquals("FINISHED", report.get("status"));
      assertEquals(List.of("FINISHED", "VOID", "VOID"), TournamentClient.each(played, "status"));
      var rated = TournamentClient.each(client.leaderboard(), "versionId");
      assertEquals(2, rated.size());
      assertTrue(rated.containsAll(finishedPair), rated.toString());
    }
  }

  private static void awaitTheFirstMatch(TournamentClient client, String id) {
    var deadline = Instant.now().plus(Duration.ofSeconds(60));
    while (TournamentClient.matchesOf(client.report(id))
        .getFirst()
        .get("status")
        .equals("RUNNING")) {
      assertTrue(Instant.now().isBefore(deadline), "the first match did not end in time");
      TournamentClient.pause();
    }
  }
}
