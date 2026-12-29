package io.github.petarnenov.millisecondauction.api.adapter.in.rest.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Saving and listing over HTTP, with the database behind it. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class StrategyApiTest {

  private static final String CODE = "export function decide() { return { bids: [] }; }";
  private static final String STORED_NAMES = "SELECT name FROM strategies WHERE name = ?";
  // A JSON escape for a character that does not survive an encoder.
  private static final String ESCAPE = "\\" + "u";

  private static TestDatabase database;
  private static TestApi api;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @Test
  void answersASaveWithTheIdentityAndNumberOfTheNewVersion() {
    var first = api.save("answering", CODE);
    var second = api.save("answering", CODE);

    assertEquals(201, first.statusCode());
    var saved = api.object(first);
    var again = api.object(second);
    assertEquals(Set.of("strategyId", "versionId", "versionNumber"), saved.keySet());
    assertEquals(1, saved.get("versionNumber"));
    assertEquals(2, again.get("versionNumber"));
    assertEquals(saved.get("strategyId"), again.get("strategyId"));
    assertNotEquals(saved.get("versionId"), again.get("versionId"));
  }

  @Test
  void listsTheHouseBotsAsStrategiesOfTheHouse() {
    var listed =
        api.objects(api.get("/api/strategies")).stream()
            .filter(entry -> "HOUSE".equals(entry.get("origin")))
            .map(entry -> entry.get("name") + " " + entry.get("versionNumber"))
            .toList();

    assertEquals(List.of("Broker 1", "Chaos 1", "Greedy 1", "Miser 1", "Sniper 1"), listed);
  }

  @Test
  void listsTheLatestVersionOfAStrategyWithoutItsCode() {
    api.save("listed", "// marker-listed-1");
    var latest = api.object(api.save("listed", "// marker-listed-2"));

    var response = api.get("/api/strategies");

    assertEquals(200, response.statusCode());
    var expected =
        Map.of(
            "strategyId",
            latest.get("strategyId"),
            "name",
            "listed",
            "origin",
            "PLAYER",
            "versionId",
            latest.get("versionId"),
            "versionNumber",
            2);
    assertEquals(
        List.of(expected),
        api.objects(response).stream()
            .filter(entry -> "listed".equals(entry.get("name")))
            .toList());
    assertFalse(response.body().contains("marker-listed"), response.body());
    assertFalse(response.body().contains("decide"), response.body());
  }

  @ParameterizedTest
  @ValueSource(strings = {"Greedy", "Sniper", "Miser", "Chaos", "Broker"})
  void refusesTheNameOfAHouseBotAndStoresNothing(String name) throws SQLException {
    var response = api.save(name, CODE);

    assertEquals(409, response.statusCode());
    assertEquals(
        Map.of("code", "HOUSE_STRATEGY", "message", "The name belongs to a house bot."),
        api.object(response));
    assertEquals(
        List.of("1"),
        database.column(
            "SELECT count(*) FROM strategy_versions v JOIN strategies s ON s.id = v.strategy_id"
                + " WHERE s.name = ?",
            name));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", " lead", "trail ", "two\nlines"})
  void refusesAnUnusableName(String name) throws SQLException {
    var response = api.save(name, CODE);

    assertInvalidRequest(response);
    assertEquals(List.of(), database.column(STORED_NAMES, name));
  }

  @Test
  void savesANameOfSixtyCharactersAndRefusesOneMore() {
    assertEquals(201, api.save("n".repeat(60), CODE).statusCode());
    assertInvalidRequest(api.save("m".repeat(61), CODE));
  }

  @Test
  void savesCodeAtTheSourceLimitAndRefusesLongerCode() throws SQLException {
    assertEquals(201, api.save("at-the-limit", "/".repeat(65_536)).statusCode());

    assertInvalidRequest(api.save("over-the-limit", "/".repeat(65_537)));
    assertEquals(List.of(), database.column(STORED_NAMES, "over-the-limit"));
  }

  @Test
  void savesAStrategyThatIsNotValid() {
    assertEquals(201, api.save("broken", "export function decide( {").statusCode());
  }

  static List<String> bodiesThatCannotBeKept() {
    return List.of(
        body("\"unstorable\"", "\"a" + ESCAPE + "0000b\""),
        body("\"unstorable\"", "\"a" + ESCAPE + "d800b\""),
        body("\"unstorable\"", "\"a" + ESCAPE + "dc00\""),
        body("\"unstorable" + ESCAPE + "0000\"", "\"x\""),
        body("\"unstorable\"", "null"),
        body("null", "\"x\""),
        "{\"name\":\"unstorable\"}",
        "{\"code\":\"x\"}");
  }

  @ParameterizedTest
  @MethodSource("bodiesThatCannotBeKept")
  void refusesASaveThatCannotBeKeptUnchanged(String body) throws SQLException {
    assertInvalidRequest(api.post("/api/strategies", body));
    assertEquals(List.of(), database.column(STORED_NAMES, "unstorable"));
  }

  private static String body(String name, String code) {
    return "{\"name\":" + name + ",\"code\":" + code + "}";
  }

  private void assertInvalidRequest(HttpResponse<String> response) {
    assertEquals(400, response.statusCode(), response.body());
    assertEquals(
        Map.of("code", "INVALID_REQUEST", "message", "The request is not valid."),
        api.object(response));
  }
}
