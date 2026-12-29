package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.error.TcpProxy;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Refusal;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Matches while the store refuses or cannot be reached. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchStoreFailureTest {

  private final TestDatabase database = TestDatabase.create();

  @ParameterizedTest
  @ValueSource(
      strings = {
        "ALTER TABLE match_seats ADD CONSTRAINT refused CHECK (credits IS NULL)",
        "ALTER TABLE match_events ADD CONSTRAINT refused CHECK (sequence < 100)"
      })
  void storesNoPartOfAResultWhenFinishingFails(String breaking) throws SQLException {
    try (var api = TestApi.start(database)) {
      var client = new MatchClient(api);
      database.execute(breaking);
      var greedy = client.versionOf("Greedy");

      var matchId = client.start(List.of(greedy, greedy), 1, Fee.NONE);

      var greedyHash =
          MatchClient.codeHashOf(MatchClient.resourceText("/strategies/house/greedy.js"));
      var voided =
          Map.of(
              "matchId", matchId, "status", "VOID", "codeHashes", List.of(greedyHash, greedyHash));
      assertEquals(voided, client.awaitEnd(matchId));
      var events = "SELECT count(*)::text FROM match_events";
      var standings = "SELECT count(credits)::text FROM match_seats";
      assertEquals(List.of("0"), database.column(events));
      assertEquals(List.of("0"), database.column(standings));
    }
  }

  @Test
  void answersABrokenStoreWithoutItsText() throws SQLException {
    try (var api = TestApi.start(database)) {
      var client = new MatchClient(api);
      var greedy = client.versionOf("Greedy");
      var matchId = client.start(List.of(greedy, greedy), 1, Fee.NONE);
      client.awaitEnd(matchId);

      database.execute("ALTER TABLE match_events RENAME TO moved_events");
      assertInternalError(client, client.events(matchId, ""));
      database.execute("ALTER TABLE matches RENAME TO moved_matches");
      assertInternalError(client, client.match(matchId));
      assertInternalError(client, start(api, greedy));
    }
  }

  @Test
  void answersAnUnreachableDatabaseAsUnavailable() {
    try (var proxy = new TcpProxy(database.host(), database.port())) {
      Map<String, Object> settings = new LinkedHashMap<>(database.settings());
      settings.put("DATABASE_URL", "jdbc:postgresql://" + proxy.address() + "/" + database.name());
      settings.put("datasources.default.connection-timeout", 1000);
      try (var api = TestApi.start(settings)) {
        var client = new MatchClient(api);
        var greedy = client.versionOf("Greedy");
        var unknown = UUID.randomUUID().toString();

        proxy.cut();

        // The first request gets a pooled connection that was used a moment ago, unchecked.
        assertStoreUnavailable(client, client.match(unknown));
        assertStoreUnavailable(client, client.events(unknown, ""));
        assertStoreUnavailable(client, start(api, greedy));
      }
    }
  }

  private static HttpResponse<String> start(TestApi api, String version) {
    var versions = MatchClient.array(List.of(version, version));
    var fee = MatchClient.fee("0", "1");
    return api.post("/api/matches", MatchClient.body(versions, "1", fee));
  }

  private static void assertInternalError(MatchClient client, HttpResponse<String> response) {
    client.assertError(response, new Refusal(500, "INTERNAL_ERROR", "The request failed."));
  }

  private static void assertStoreUnavailable(MatchClient client, HttpResponse<String> response) {
    client.assertError(
        response,
        new Refusal(503, "STORE_UNAVAILABLE", "The data cannot be reached at the moment."));
  }
}
