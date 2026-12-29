package io.github.petarnenov.millisecondauction.api.adapter.in.startup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.error.TcpProxy;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease.LeasedRunnerProcess;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease.SocketDirectory;
import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What a start of the API does to a database, and what it offers afterwards. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class StartupTest {

  private static final String VERSIONS =
      "SELECT s.name || ' ' || s.origin || ' ' || v.version_number FROM strategy_versions v"
          + " JOIN strategies s ON s.id = v.strategy_id ORDER BY s.name, v.version_number";
  private static final List<String> FIRST_VERSIONS =
      List.of(
          "Broker HOUSE 1", "Chaos HOUSE 1", "Greedy HOUSE 1", "Miser HOUSE 1", "Sniper HOUSE 1");

  private final TestDatabase database = TestDatabase.create();

  @Test
  void preparesAnEmptyDatabaseAndAddsNothingAtTheNextStart() throws SQLException {
    start();
    assertEquals(FIRST_VERSIONS, database.column(VERSIONS));

    start();

    assertEquals(FIRST_VERSIONS, database.column(VERSIONS));
  }

  @Test
  void addsOneVersionOfAHouseBotWhoseCodeDiffers() throws SQLException {
    start();
    database.execute(
        "INSERT INTO strategy_versions (id, strategy_id, version_number, code)"
            + " SELECT gen_random_uuid(), id, 2, 'older code' FROM strategies"
            + " WHERE name = 'Greedy'");

    start();
    start();

    var greedy =
        "SELECT v.code FROM strategy_versions v JOIN strategies s ON s.id = v.strategy_id"
            + " WHERE s.name = 'Greedy' ORDER BY v.version_number";
    var shipped = HouseBot.GREEDY.source().code();
    assertEquals(List.of(shipped, "older code", shipped), database.column(greedy));
    assertEquals(FIRST_VERSIONS.size() + 2, database.column(VERSIONS).size());
  }

  @Test
  void offersMetricsAndNoOtherManagementEndpoint() {
    try (var api = TestApi.start(database)) {
      api.get("/api/strategies");

      var metrics = api.get("/metrics");

      assertEquals(200, metrics.statusCode());
      Stream.of("jvm.memory.used", "hikaricp.connections", "http.server.requests")
          .forEach(name -> assertTrue(metrics.body().contains(name), name));
      var others =
          List.of(
              "/info",
              "/beans",
              "/env",
              "/loggers",
              "/routes",
              "/refresh",
              "/stop",
              "/threaddump",
              "/caches",
              "/flyway");
      assertEquals(
          List.of(), others.stream().filter(path -> api.get(path).statusCode() != 404).toList());
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"DATABASE_URL", "DATABASE_USERNAME", "DATABASE_PASSWORD", "BOT_RUNNER_LIB"})
  void doesNotStartWithoutASettingAndNamesIt(String name) {
    Map<String, Object> settings = new LinkedHashMap<>(database.settings());
    settings.remove(name);

    var failure = assertThrows(RuntimeException.class, () -> TestApi.start(settings).close());

    var messages = messagesOf(failure);
    assertTrue(messages.contains(name), messages);
  }

  @Test
  void answersHealthWithTheStatusAlone() {
    try (var api = TestApi.start(database)) {
      var health = api.get("/health");

      assertEquals(200, health.statusCode());
      assertEquals("{\"status\":\"UP\"}", health.body());
    }
  }

  @Test
  void answersHealthAsDownWithoutTheTextOfTheDatabaseFailure() {
    try (var proxy = new TcpProxy(database.host(), database.port())) {
      Map<String, Object> settings = new LinkedHashMap<>(database.settings());
      settings.put("DATABASE_URL", "jdbc:postgresql://" + proxy.address() + "/" + database.name());
      settings.put("datasources.default.connection-timeout", 1000);
      try (var api = TestApi.start(settings)) {
        assertEquals(200, api.get("/health").statusCode());

        proxy.cut();
        var health = api.get("/health");

        assertEquals(503, health.statusCode());
        assertEquals("{\"status\":\"DOWN\"}", health.body());
      }
    }
  }

  static Stream<Map<String, String>> runnerSettingsThatNameNotExactlyOneRunner() {
    return Stream.of(
        Map.of(),
        Map.of("BOT_RUNNER_LIB", "lib", "BOT_RUNNER_SOCKETS", "sockets"),
        Map.of("BOT_RUNNER_LIB", ""),
        Map.of("BOT_RUNNER_SOCKETS", ""));
  }

  @ParameterizedTest
  @MethodSource("runnerSettingsThatNameNotExactlyOneRunner")
  void doesNotStartWithoutExactlyOneRunnerSettingAndNamesBoth(Map<String, String> runner) {
    Map<String, Object> settings = new LinkedHashMap<>(database.settings());
    settings.remove("BOT_RUNNER_LIB");
    settings.putAll(runner);

    var failure = assertThrows(RuntimeException.class, () -> TestApi.start(settings).close());

    var messages = messagesOf(failure);
    assertTrue(
        messages.contains("exactly one of BOT_RUNNER_LIB and BOT_RUNNER_SOCKETS must be set"),
        messages);
  }

  // No runner is there at the start, so each one is leased at its first call.
  @Test
  void reachesEachRunnerInItsOwnDirectoryFromItsFirstCall()
      throws IOException, InterruptedException {
    Map<String, Object> settings = new LinkedHashMap<>(database.settings());
    settings.remove("BOT_RUNNER_LIB");

    try (var sockets = SocketDirectory.create()) {
      settings.put("BOT_RUNNER_SOCKETS", sockets.path().toString());
      try (var api = TestApi.start(settings);
          var _ = new LeasedRunnerProcess(sockets.path().resolve("validations"));
          var _ = new LeasedRunnerProcess(sockets.path().resolve("matches"))) {
        var validated = api.validate("export function decide() { return { bids: [] }; }");
        assertEquals(200, validated.statusCode(), validated.body());

        var client = new MatchClient(api);
        var greedy = client.versionOf("Greedy");
        var match = client.start(List.of(greedy, greedy), 1, MatchClient.Fee.NONE);
        assertEquals("FINISHED", client.awaitEnd(match).get("status"));
      }
    }
  }

  private static String messagesOf(Throwable failure) {
    return Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
        .map(Throwable::getMessage)
        .toList()
        .toString();
  }

  private void start() {
    TestApi.start(database).close();
  }
}
