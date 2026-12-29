package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.error.TcpProxy;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament.TournamentClient.Refusal;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.application.match.StartMatch;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Tournaments and the leaderboard while the store or the queue fails. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class TournamentFailureTest {

  private final TestDatabase database = TestDatabase.create();

  @Test
  void answersAnUnreachableDatabaseAsUnavailableForEveryOperation() {
    try (var proxy = new TcpProxy(database.host(), database.port())) {
      Map<String, Object> settings = new LinkedHashMap<>(database.settings());
      settings.put("DATABASE_URL", "jdbc:postgresql://" + proxy.address() + "/" + database.name());
      settings.put("datasources.default.connection-timeout", 1000);
      try (var api = TestApi.start(settings)) {
        var client = new TournamentClient(api);
        var versions = new MatchClient(api).houseVersions();

        proxy.cut();

        for (var response :
            List.of(
                client.tournament(UUID.randomUUID().toString()),
                client.requestStart(versions, 1, Fee.NONE),
                client.requestLeaderboard())) {
          client.assertRefused(
              response,
              Refusal.STORE_UNAVAILABLE,
              proxy.address(),
              database.name(),
              "jdbc",
              "Exception");
        }
      }
    }
  }

  @Test
  void answersABrokenStoreWithoutItsTextAndStoresNoPartOfATournament() throws SQLException {
    try (var api = TestApi.start(database)) {
      var client = new TournamentClient(api);
      var versions = new MatchClient(api).houseVersions();
      database.execute("ALTER TABLE tournament_matches RENAME TO moved_matches_of_tournaments");

      for (var response :
          List.of(client.requestStart(versions, 1, Fee.NONE), client.requestLeaderboard())) {
        assertInternalError(client, response);
      }

      for (var table :
          List.of("tournaments", "tournament_participants", "matches", "match_seats")) {
        assertEquals(List.of("0"), database.column("SELECT count(*)::text FROM " + table), table);
      }
      database.execute("ALTER TABLE tournaments RENAME TO moved_tournaments");
      assertInternalError(client, client.tournament(UUID.randomUUID().toString()));
    }
  }

  // The queue refuses once the API is stopping. The next start voids what waits.
  @Test
  void answersARefusingQueueAsAFailureAndKeepsTheStoredTournament() throws Exception {
    String tournamentId;
    try (var api = TestApi.start(database)) {
      var client = new TournamentClient(api);
      var versions = new MatchClient(api).houseVersions().subList(0, 2);
      ((AutoCloseable) api.bean(Executor.class, StartMatch.EXECUTOR)).close();

      var response = client.requestStart(versions, 1, Fee.NONE);

      client.assertRefused(
          response,
          Refusal.INTERNAL_ERROR,
          "RejectedExecutionException",
          "ThreadPoolExecutor",
          "MatchExecutor");
      tournamentId = database.column("SELECT id::text FROM tournaments").getFirst();
      assertEquals(List.of("RUNNING"), database.column("SELECT status FROM matches"));
    }

    try (var api = TestApi.start(database)) {
      var report = new TournamentClient(api).report(tournamentId);

      assertEquals("FINISHED", report.get("status"));
      assertEquals(
          List.of("VOID"), TournamentClient.each(TournamentClient.matchesOf(report), "status"));
    }
  }

  private static void assertInternalError(TournamentClient client, HttpResponse<String> response) {
    client.assertRefused(
        response,
        Refusal.INTERNAL_ERROR,
        "relation",
        "does not exist",
        "SELECT",
        "INSERT",
        "tournament",
        "Exception");
  }
}
