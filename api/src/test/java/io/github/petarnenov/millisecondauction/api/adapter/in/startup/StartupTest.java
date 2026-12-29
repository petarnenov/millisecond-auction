package io.github.petarnenov.millisecondauction.api.adapter.in.startup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What a start of the API does to a database, and what it offers afterwards. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class StartupTest {

  private static final String VERSIONS =
      "SELECT s.name || ' ' || s.origin || ' ' || v.version_number FROM strategy_versions v"
          + " JOIN strategies s ON s.id = v.strategy_id ORDER BY s.name, v.version_number";
  private static final List<String> FIRST_VERSIONS =
      List.of("Chaos HOUSE 1", "Greedy HOUSE 1", "Miser HOUSE 1", "Sniper HOUSE 1");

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
    assertEquals(6, database.column(VERSIONS).size());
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
              "/health",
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

    var messages =
        Stream.iterate((Throwable) failure, cause -> cause != null, Throwable::getCause)
            .map(Throwable::getMessage)
            .toList()
            .toString();
    assertTrue(messages.contains(name), messages);
  }

  private void start() {
    TestApi.start(database).close();
  }
}
