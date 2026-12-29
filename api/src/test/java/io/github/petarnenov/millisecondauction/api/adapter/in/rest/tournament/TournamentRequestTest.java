package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament.TournamentClient.Refusal;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Requests that are refused with a fixed text, and leave nothing behind. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class TournamentRequestTest {

  private static final String RAW_SQL = "SELECT code FROM strategy_versions; DROP TABLE matches";
  private static final String RAW_HOST = "db.internal.example:5432";
  private static final String FEE = "{\"credits\":0,\"instructions\":1}";

  private static TestDatabase database;
  private static TestApi api;
  private static TournamentClient client;
  private static String greedy;
  private static String sniper;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    client = new TournamentClient(api);
    var matches = new MatchClient(api);
    greedy = matches.versionOf("Greedy");
    sniper = matches.versionOf("Sniper");
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  static Stream<String> invalidBodies() {
    var two = TournamentClient.array(List.of(greedy, sniper));
    var nine = new ArrayList<String>();
    Stream.generate(() -> UUID.randomUUID().toString()).limit(9).forEach(nine::add);
    return Stream.concat(
        Stream.of(
            "",
            "null",
            "[]",
            "{}",
            "{\"seed\":",
            RAW_SQL,
            TournamentClient.body(null, "1", FEE),
            TournamentClient.body("null", "1", FEE),
            TournamentClient.body("\"" + greedy + "\"", "1", FEE),
            TournamentClient.body("[]", "1", FEE),
            TournamentClient.body("[\"" + greedy + "\"]", "1", FEE),
            TournamentClient.body("[\"" + greedy + "\",null]", "1", FEE),
            TournamentClient.body("[\"" + greedy + "\",\"" + RAW_HOST + "\"]", "1", FEE),
            TournamentClient.body(TournamentClient.array(nine), "1", FEE),
            TournamentClient.body(TournamentClient.array(Collections.nCopies(2, greedy)), "1", FEE),
            TournamentClient.body(two, null, FEE),
            TournamentClient.body(two, "null", FEE),
            TournamentClient.body(two, "\"1\"", FEE),
            TournamentClient.body(two, "1.5", FEE),
            TournamentClient.body(two, "9007199254740992", FEE),
            TournamentClient.body(two, "-9007199254740992", FEE),
            TournamentClient.body(two, "1", null),
            TournamentClient.body(two, "1", "null")),
        Stream.of(
                "{\"instructions\":1}",
                "{\"credits\":0}",
                "{\"credits\":-1,\"instructions\":1}",
                "{\"credits\":0,\"instructions\":0}",
                "{\"credits\":\"0\",\"instructions\":1}")
            .map(fee -> TournamentClient.body(two, "1", fee)));
  }

  @ParameterizedTest
  @MethodSource("invalidBodies")
  void refusesAnInvalidBodyAndStoresNothing(String body) throws SQLException {
    var response = client.post(body);

    client.assertRefused(response, Refusal.INVALID_REQUEST, RAW_SQL, RAW_HOST, "Exception");
    assertNothingStored();
  }

  @Test
  void refusesAVersionThatDoesNotExistAndStoresNothing() throws SQLException {
    var unknown = UUID.randomUUID().toString();

    var response = client.requestStart(List.of(greedy, sniper, unknown), 1, Fee.NONE);

    client.assertRefused(response, Refusal.STRATEGY_NOT_FOUND, unknown, "Exception");
    assertNothingStored();
  }

  @Test
  void answersAnUnknownTournamentAsNotFound() {
    var unknown = UUID.randomUUID().toString();

    client.assertRefused(client.tournament(unknown), Refusal.NOT_FOUND, unknown, "Exception");
  }

  @ParameterizedTest
  @ValueSource(strings = {"not-an-id", "1"})
  void refusesATournamentIdThatIsNone(String id) {
    client.assertRefused(client.tournament(id), Refusal.INVALID_REQUEST, "UUID", "Exception");
  }

  private static void assertNothingStored() throws SQLException {
    for (var table :
        List.of(
            "tournaments",
            "tournament_participants",
            "tournament_matches",
            "matches",
            "match_seats")) {
      assertEquals(List.of("0"), database.column("SELECT count(*)::text FROM " + table), table);
    }
  }
}
