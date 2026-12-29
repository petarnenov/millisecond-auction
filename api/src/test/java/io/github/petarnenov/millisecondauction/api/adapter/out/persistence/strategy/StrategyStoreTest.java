package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.application.strategy.HouseStrategyException;
import io.github.petarnenov.millisecondauction.api.application.strategy.SaveStrategy;
import io.github.petarnenov.millisecondauction.api.domain.strategy.InvalidStrategyException;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Versions in a real database, saved with the credentials of the API. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class StrategyStoreTest {

  private static final String VERSIONS_OF =
      "SELECT v.version_number::text FROM strategy_versions v"
          + " JOIN strategies s ON s.id = v.strategy_id WHERE s.name = ?"
          + " ORDER BY v.version_number";
  private static final String STORED_BYTES =
      "SELECT encode(convert_to(code, 'UTF8'), 'hex') FROM strategy_versions WHERE id = ?::uuid";

  private static TestDatabase database;
  private static TestApi api;
  private static SaveStrategy saveStrategy;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    saveStrategy = api.bean(SaveStrategy.class);
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @Test
  void leavesTheFirstVersionByteIdenticalWhenAStrategyIsSavedAgain() throws SQLException {
    var code = "  export function decide() {}\r\n\t// " + Character.toString(0x1D11E) + "\n";
    var first = save("kept", code);

    var second = save("kept", "another");

    assertEquals(1, first.versionNumber());
    assertEquals(2, second.versionNumber());
    assertEquals(first.strategyId(), second.strategyId());
    var expected = HexFormat.of().formatHex(code.getBytes(StandardCharsets.UTF_8));
    assertEquals(List.of(expected), database.column(STORED_BYTES, first.versionId().toString()));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "UPDATE strategy_versions SET code = 'changed'",
        "UPDATE strategy_versions SET version_number = version_number",
        "DELETE FROM strategy_versions",
        "TRUNCATE strategy_versions CASCADE",
        "TRUNCATE strategies CASCADE"
      })
  void refusesToChangeOrRemoveAStoredVersion(String statement) throws SQLException {
    var all = "SELECT id::text || code FROM strategy_versions ORDER BY id";
    var before = database.column(all);

    var refusal = assertThrows(SQLException.class, () -> database.execute(statement));

    assertTrue(refusal.getMessage().contains("a strategy version is immutable"));
    assertEquals(before, database.column(all));
  }

  @Test
  void numbersParallelSavesOfANewNameOneByOne() throws Exception {
    var numbers = saveInParallel("parallel-new", 8);

    assertEquals(IntStream.rangeClosed(1, 8).boxed().toList(), numbers);
  }

  @Test
  void numbersParallelSavesOfAKnownNameOneByOne() throws Exception {
    save("parallel-known", "first");

    var numbers = saveInParallel("parallel-known", 8);

    assertEquals(IntStream.rangeClosed(2, 9).boxed().toList(), numbers);
  }

  @Test
  void keepsNoStrategyWhenItsVersionCannotBeStored() throws SQLException {
    database.execute(
        "ALTER TABLE strategy_versions ADD CONSTRAINT refused CHECK (code <> 'refused-code')");

    assertThrows(RuntimeException.class, () -> save("half-saved", "refused-code"));

    assertEquals(
        List.of(), database.column("SELECT name FROM strategies WHERE name = ?", "half-saved"));
  }

  @Test
  void addsNoVersionToAHouseBot() throws SQLException {
    assertThrows(HouseStrategyException.class, () -> save("Greedy", "mine"));

    assertEquals(List.of("1"), database.column(VERSIONS_OF, "Greedy"));
  }

  @Test
  void storesNothingForCodeAboveTheSourceLimit() throws SQLException {
    assertThrows(InvalidStrategyException.class, () -> save("too-long", "x".repeat(65_537)));

    assertEquals(
        List.of(), database.column("SELECT name FROM strategies WHERE name = ?", "too-long"));
  }

  private static StrategyVersion save(String name, String code) {
    return saveStrategy.save(new StrategyName(name), new StrategyCode(code));
  }

  private static List<Integer> saveInParallel(String name, int count)
      throws InterruptedException, ExecutionException {
    Callable<Integer> one = () -> save(name, "code").versionNumber();
    try (var threads = Executors.newFixedThreadPool(count)) {
      var saved = threads.invokeAll(Collections.nCopies(count, one));
      var numbers = new java.util.ArrayList<Integer>();
      for (var version : saved) {
        numbers.add(version.get());
      }
      Collections.sort(numbers);
      return numbers;
    }
  }
}
