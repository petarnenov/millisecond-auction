package io.github.petarnenov.millisecondauction.api.adapter.in.rest.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.LogCapture;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Every error has a fixed body, and neither a body nor the log repeats what was sent. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class ErrorResponseTest {

  private static final String MARKER = "marker-8d1f0c";
  private static final String PASSES = "export function decide() { return { bids: [] }; }";

  private final TestDatabase database = TestDatabase.create();

  @TempDir private Path emptyLibraries;

  @Test
  void answersRequestsOfTheWrongShapeWithFixedBodies() {
    try (var api = TestApi.start(database);
        var log = new LogCapture()) {
      var malformed = "{\"name\":\"x\",\"code\":\"" + MARKER;

      assertInvalidRequest(api, api.post("/api/strategies", malformed));
      assertInvalidRequest(api, api.post("/api/strategies/validate", malformed));
      assertInvalidRequest(api, api.post("/api/strategies", "[\"" + MARKER + "\"]"));
      assertInvalidRequest(api, api.save("", "// " + MARKER));
      assertError(
          api,
          api.save("Greedy", "// " + MARKER),
          409,
          "HOUSE_STRATEGY",
          "The name belongs to a house bot.");
      assertError(
          api, api.get("/api/" + MARKER), 404, "NOT_FOUND", "There is nothing at this address.");
      assertError(
          api,
          api.send(api.request("/api/strategies").DELETE()),
          405,
          "REQUEST_REFUSED",
          "The request was refused.");
      assertError(
          api,
          api.send(
              api.request("/api/strategies")
                  .header("Content-Type", "text/plain")
                  .POST(BodyPublishers.ofString(MARKER))),
          415,
          "REQUEST_REFUSED",
          "The request was refused.");
      assertFalse(log.text().contains(MARKER), "the log repeats a refused request");
    }
  }

  @Test
  void keepsTheCodeOfAFailedStrategyOutOfTheLog() {
    try (var api = TestApi.start(database);
        var log = new LogCapture()) {
      var code = "export function decide() { throw new Error('" + MARKER + "'); }";

      var response = api.validate(code);

      assertEquals(200, response.statusCode());
      assertEquals(Map.of("code", "EXCEPTION", "round", 1), api.object(response).get("problem"));
      assertFalse(response.body().contains(MARKER), response.body());
      assertFalse(log.text().contains(MARKER), "the log repeats a failed strategy");
    }
  }

  @Test
  void answersABrokenStoreWithoutItsText() throws SQLException {
    try (var api = TestApi.start(database)) {
      database.execute("ALTER TABLE strategies RENAME TO moved");

      assertError(api, api.get("/api/strategies"), 500, "INTERNAL_ERROR", "The request failed.");
    }
  }

  @Test
  void keepsTheCodeThatTheStoreRefusedOutOfTheBodyAndTheLog() throws SQLException {
    try (var api = TestApi.start(database);
        var log = new LogCapture()) {
      database.execute(
          "ALTER TABLE strategy_versions ADD CONSTRAINT refused CHECK (code NOT LIKE '%marker%')");

      var response = api.save("refused-by-the-store", "// " + MARKER);

      assertError(api, response, 500, "INTERNAL_ERROR", "The request failed.");
      assertFalse(log.text().contains(MARKER), "the log repeats the code");
    }
  }

  @Test
  void answersAnUnreachableDatabaseAsUnavailable() {
    try (var proxy = new TcpProxy(database.host(), database.port())) {
      Map<String, Object> settings = new LinkedHashMap<>(database.settings());
      settings.put("DATABASE_URL", "jdbc:postgresql://" + proxy.address() + "/" + database.name());
      settings.put("datasources.default.connection-timeout", 1000);
      try (var api = TestApi.start(settings);
          var log = new LogCapture()) {
        assertEquals(200, api.get("/api/strategies").statusCode());

        proxy.cut();

        // The first request gets a pooled connection that was used a moment ago, unchecked.
        assertStoreUnavailable(api, api.get("/api/strategies"));
        assertStoreUnavailable(api, api.save("unreachable", "// " + MARKER));
        assertTrue(log.text().contains("The store cannot be reached"));
        assertFalse(log.text().contains(MARKER), "the log repeats the code");
      }
    }
  }

  @Test
  void answersAConnectionLostInsideATransactionAsUnavailable() throws SQLException {
    try (var api = TestApi.start(database);
        var holder = database.connect();
        var statement = holder.createStatement()) {
      api.save("locked", "first");
      holder.setAutoCommit(false);
      statement.execute("SELECT id FROM strategies WHERE name = 'locked' FOR UPDATE");

      var blocked = CompletableFuture.supplyAsync(() -> api.save("locked", "second"));
      var waiting =
          "SELECT pid::text FROM pg_stat_activity"
              + " WHERE datname = current_database() AND wait_event_type = 'Lock'";
      while (database.column(waiting).isEmpty()) {
        assertFalse(blocked.isDone(), "the save did not wait for the strategy");
        Thread.onSpinWait();
      }
      database.column("SELECT pg_terminate_backend(?::int)::text", database.column(waiting).get(0));

      assertStoreUnavailable(api, blocked.join());
    }
  }

  @Test
  void answersASafetyStopAsValidationUnavailableAndStaysUsable() throws IOException {
    try (var api = TestApi.start(database);
        var log = new LogCapture()) {
      var response = api.validate("// " + MARKER + "\n" + uncancellable());

      assertValidationUnavailable(api, response);
      assertTrue(log.text().contains("A validation ended without a result"));
      assertFalse(log.text().contains(MARKER), "the log repeats a void strategy");
      assertEquals(Boolean.TRUE, api.object(api.validate(PASSES)).get("valid"));
    }
  }

  @Test
  void answersARunnerThatCannotStartAsValidationUnavailable() {
    Map<String, Object> settings = new LinkedHashMap<>(database.settings());
    settings.put("BOT_RUNNER_LIB", emptyLibraries.toString());
    try (var api = TestApi.start(settings);
        var log = new LogCapture()) {
      var response = api.validate("// " + MARKER + "\n" + PASSES);

      assertValidationUnavailable(api, response);
      assertTrue(log.text().contains("A validation ended without a result"));
      assertFalse(log.text().contains(MARKER), "the log repeats a void strategy");
    }
  }

  private static String uncancellable() throws IOException {
    try (InputStream code =
        ErrorResponseTest.class.getResourceAsStream("/strategies/match/uncancellable.js")) {
      return new String(code.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static void assertInvalidRequest(TestApi api, HttpResponse<String> response) {
    assertError(api, response, 400, "INVALID_REQUEST", "The request is not valid.");
  }

  private static void assertStoreUnavailable(TestApi api, HttpResponse<String> response) {
    assertError(
        api, response, 503, "STORE_UNAVAILABLE", "The strategies cannot be reached at the moment.");
  }

  private static void assertValidationUnavailable(TestApi api, HttpResponse<String> response) {
    assertError(
        api,
        response,
        503,
        "VALIDATION_UNAVAILABLE",
        "The strategy cannot be validated at the moment.");
  }

  private static void assertError(
      TestApi api, HttpResponse<String> response, int status, String code, String message) {
    assertEquals(
        List.of(status, Map.of("code", code, "message", message)),
        List.of(response.statusCode(), api.object(response)),
        response.body());
  }
}
