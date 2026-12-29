package io.github.petarnenov.millisecondauction.api.adapter.in.rest.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Validation over HTTP, with the real bot runner behind it. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class ValidationApiTest {

  private static final Map<String, Object> VALID = Map.of("valid", true, "rounds", 5);
  private static final String PASSES = "export function decide() { return { bids: [] }; }";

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

  static Stream<Arguments> brokenStrategies() {
    return Stream.of(
        broken("SYNTAX_ERROR", "export function decide( {"),
        broken("MISSING_DECIDE", "export function other() {}"),
        broken("INVALID_OUTPUT", returning("{ bids: 5 }")),
        // Bids the runner passes on and the engine refuses: an unknown job, more than the credits.
        broken("INVALID_OUTPUT", returning("{ bids: [{ jobId: 999, price: 1 }] }")),
        broken(
            "INVALID_OUTPUT",
            "export function decide({ jobs }) {"
                + " return { bids: [{ jobId: jobs[0].id, price: 1001 }] }; }"),
        broken("EXCEPTION", "export function decide() { throw new Error('boom'); }"),
        broken("EXCEPTION", "throw new SyntaxError(); export function decide() {}"),
        broken("EXCEPTION", "export function decide(input, x = JSON.parse('{')) {}"),
        broken("LIMIT_EXCEEDED", "export function decide() { while (true) {} }"),
        broken("LIMIT_EXCEEDED", PASSES + " ".repeat(65_537 - PASSES.length())));
  }

  @ParameterizedTest
  @MethodSource("brokenStrategies")
  void reportsWhatIsWrongInTheFirstRound(String problem, String code) {
    var response = api.validate(code);

    assertEquals(200, response.statusCode(), response.body());
    assertEquals(
        Map.of("valid", false, "rounds", 0, "problem", Map.of("code", problem, "round", 1)),
        api.object(response));
  }

  @Test
  void reportsTheRoundInWhichAStrategyFailed() {
    var code =
        "export function decide({ round }) {"
            + " if (round === 3) throw new Error(); return { bids: [] }; }";

    var response = api.validate(code);

    assertEquals(
        Map.of("valid", false, "rounds", 2, "problem", Map.of("code", "EXCEPTION", "round", 3)),
        api.object(response));
  }

  static Stream<String> validStrategies() {
    return Stream.concat(
        Stream.of(HouseBot.values()).map(bot -> bot.source().code()),
        Stream.of(sample(), PASSES + " ".repeat(65_536 - PASSES.length())));
  }

  @ParameterizedTest
  @MethodSource("validStrategies")
  void acceptsAStrategyThatAnswersEveryRound(String code) {
    var response = api.validate(code);

    assertEquals(200, response.statusCode(), response.body());
    assertEquals(VALID, api.object(response));
  }

  @Test
  void answersTheSameForTheSameCodeEveryTime() {
    var code = sample();

    assertEquals(api.validate(code).body(), api.validate(code).body());
  }

  @Test
  void answersTwoValidationsThatArriveTogether() {
    var syntaxError = CompletableFuture.supplyAsync(() -> api.validate("function ("));
    var valid = CompletableFuture.supplyAsync(() -> api.validate(sample()));

    assertEquals(VALID, api.object(valid.join()));
    assertEquals(
        Map.of("code", "SYNTAX_ERROR", "round", 1), api.object(syntaxError.join()).get("problem"));
  }

  @Test
  void storesNothing() throws SQLException {
    var count = "SELECT count(*) FROM strategy_versions";
    var before = database.column(count);

    api.validate(sample());

    assertEquals(before, database.column(count));
  }

  @Test
  void neverRepeatsTextOfTheStrategy() {
    var response =
        api.validate("export function decide() { throw new Error('marker-thrown-text'); }");

    assertFalse(response.body().contains("marker-thrown-text"), response.body());
  }

  @Test
  void refusesCodeThatCannotBeKeptUnchanged() {
    var escape = "\\" + "u";
    var bodies =
        List.of(
            "{\"code\":\"a" + escape + "0000b\"}",
            "{\"code\":\"a" + escape + "d800b\"}",
            "{\"code\":null}",
            "{}");

    var statuses =
        bodies.stream()
            .map(body -> api.post("/api/strategies/validate", body))
            .map(HttpResponse::statusCode)
            .toList();

    assertEquals(List.of(400, 400, 400, 400), statuses);
  }

  private static Arguments broken(String problem, String code) {
    return Arguments.of(problem, code);
  }

  private static String returning(String output) {
    return "export function decide() { return " + output + "; }";
  }

  private static String sample() {
    try (InputStream code = ValidationApiTest.class.getResourceAsStream("/strategies/sample.js")) {
      return new String(code.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException failure) {
      throw new java.io.UncheckedIOException(failure);
    }
  }
}
