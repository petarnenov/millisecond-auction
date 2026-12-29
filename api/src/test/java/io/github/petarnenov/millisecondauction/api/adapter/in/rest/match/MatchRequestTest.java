package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import static io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.array;
import static io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.body;
import static io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.fee;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.LogCapture;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Refusal;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Requests for matches that are refused with a fixed body, and the ones at the limits. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchRequestTest {

  private static final String NULL = "null";
  private static final String FEE = "{\"credits\":1,\"instructions\":50}";
  private static final String MARKER = "marker-3b77e1";

  private static TestDatabase database;
  private static TestApi api;
  private static MatchClient client;
  private static String greedy;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    client = new MatchClient(api);
    greedy = client.versionOf("Greedy");
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  private String storedBefore;

  @BeforeEach
  void countStoredMatches() throws SQLException {
    storedBefore = storedMatches();
  }

  // An empty column leaves the field out; the word null sends a JSON null.
  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
                              | 1     | 50
          null                | 1     | 50
          "1"                 | 1     | 50
          1.5                 | 1     | 50
          1.0e3               | 1     | 50
          true                | 1     | 50
          9007199254740992    | 1     | 50
          -9007199254740992   | 1     | 50
          9223372036854775808 | 1     | 50
          100000000000000000000000000000 | 1 | 50
          1                   |       | 50
          1                   | null  | 50
          1                   | "1"   | 50
          1                   | 0.5   | 50
          1                   | -1    | 50
          1                   | 9007199254740992 | 50
          1                   | 1     |
          1                   | 1     | null
          1                   | 1     | "50"
          1                   | 1     | 50.5
          1                   | 1     | 0
          1                   | 1     | -1
          1                   | 1     | 9007199254740992
          """)
  void refusesANumberThatIsNotAWholeNumberInRange(String seed, String credits, String instructions)
      throws SQLException {
    var versions = array(List.of(greedy, greedy));

    var response = start(body(versions, seed, fee(credits, instructions)));

    assertRefused(response);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 9})
  void refusesANumberOfBotsOutOfRange(int bots) throws SQLException {
    assertRefused(start(body(array(Collections.nCopies(bots, greedy)), "1", FEE)));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "[]",
        "{",
        "{\"seed\":\"" + MARKER,
        "\"" + MARKER + "\"",
        "{}",
        "{\"strategyVersionIds\":[null,null],\"seed\":1,\"thinkingFee\":" + FEE + "}",
        "{\"strategyVersionIds\":null,\"seed\":1,\"thinkingFee\":" + FEE + "}",
        "{\"strategyVersionIds\":[\"" + MARKER + "\"],\"seed\":1,\"thinkingFee\":" + FEE + "}",
        "{\"seed\":1,\"thinkingFee\":" + FEE + "}",
        "{\"strategyVersionIds\":[],\"seed\":1,\"thinkingFee\":null}",
        "{\"strategyVersionIds\":[],\"seed\":1}"
      })
  void refusesARequestOfTheWrongShape(String request) throws SQLException {
    try (var log = new LogCapture()) {
      assertRefused(start(request));
      assertFalse(log.text().contains(MARKER), "the log repeats a refused request");
    }
  }

  @Test
  void refusesAVersionThatDoesNotExistAndStoresNothing() throws SQLException {
    var versions = array(List.of(greedy, UUID.randomUUID().toString()));

    var response = start(body(versions, "1", FEE));

    client.assertError(
        response,
        new Refusal(404, "STRATEGY_NOT_FOUND", "A chosen strategy version does not exist."));
    assertEquals(storedBefore, storedMatches());
  }

  private static String storedMatches() throws SQLException {
    var count =
        "SELECT (SELECT count(*) FROM matches) || ' ' || (SELECT count(*) FROM match_seats)";
    return database.column(count).getFirst();
  }

  @Test
  void answersAMatchThatDoesNotExistAsNotFound() {
    var unknown = UUID.randomUUID().toString();

    for (var response : List.of(client.match(unknown), client.events(unknown, ""))) {
      client.assertError(
          response, new Refusal(404, "NOT_FOUND", "There is nothing at this address."));
    }
    client.assertInvalidRequest(client.match("not-an-id"));
  }

  @ParameterizedTest
  @CsvSource({
    "9007199254740991, 0, 1",
    "-9007199254740991, 9007199254740991, 9007199254740991",
    "0, 1, 1"
  })
  void acceptsTheNumbersAtTheLimits(long seed, long credits, long instructions)
      throws SQLException {
    var matchId = client.start(List.of(greedy, greedy), seed, new Fee(credits, instructions));

    var stored =
        "SELECT concat_ws(' ', seed, fee_credits, fee_instructions) FROM matches"
            + " WHERE id = ?::uuid";
    assertEquals(
        List.of(seed + " " + credits + " " + instructions), database.column(stored, matchId));
    client.awaitEnd(matchId);
  }

  @Test
  void seatsEightBotsWithTheSameVersionMoreThanOnce() throws SQLException {
    var matchId = client.start(Collections.nCopies(8, greedy), 1, Fee.NONE);

    assertEquals("FINISHED", client.awaitEnd(matchId).get("status"));
    var seats = "SELECT seat::text FROM match_seats WHERE match_id = ?::uuid ORDER BY seat";
    assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8"), database.column(seats, matchId));
  }

  private static HttpResponse<String> start(String request) {
    return api.post("/api/matches", request);
  }

  // Refused before anything is stored.
  private void assertRefused(HttpResponse<String> response) throws SQLException {
    client.assertInvalidRequest(response);
    assertEquals(storedBefore, storedMatches());
  }
}
