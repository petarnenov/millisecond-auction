package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.STATEMENT_LIMIT;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decide;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decideBody;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.fixedPool;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.fixture;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.input;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class StatementCountTest {

  @AutoClose private static final StrategySandbox SANDBOX = new StrategySandbox();

  private static final int COLD_RUNS = 3;
  private static final int WARM_RUNS = 20;
  private static final int CONCURRENT_CALLERS = 4;
  private static final int CONCURRENT_CALLS = 2 * CONCURRENT_CALLERS;

  private record Counts(long raw, long charged) {
    static Counts of(MeteredResult metered) {
      return new Counts(metered.countAtStop(), metered.result().executedStatements());
    }
  }

  @Test
  void countsNothingForAnEmptyDecide() throws InterruptedException {
    assertEquals(0, decide(SANDBOX, decideBody("")).executedStatements());
  }

  @Test
  void countsNoStatementOfTheSandboxItself() throws InterruptedException {
    assertEquals(1, decide(SANDBOX, decideBody("return { bids: [] };")).executedStatements());
  }

  @Test
  void countsGettersThatRunWhileTheOutputIsRead() throws InterruptedException {
    assertEquals(
        2,
        decide(SANDBOX, decideBody("return { get bids() { return []; } };")).executedStatements());
  }

  @ParameterizedTest
  @CsvSource({
    "sample/intent",
    "sample/busy",
    "sample/uncaught-error",
    "loop/while-empty",
    "loop/catches-the-stop",
    "loop/async",
    "loop/to-json",
    "recursion/uncaught",
    "recursion/caught",
    "stack/built-in-reaction"
  })
  void countsTheSameRawAndChargedStatementsInEveryRun(String name)
      throws InterruptedException, ExecutionException {
    var runs = measure(name);

    Counts expected = runs.getFirst();
    assertEquals(List.of(expected), runs.stream().distinct().toList());
    assertEquals(expected.raw(), expected.charged());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "memory/array-fill",
        "memory/caught-in-loop",
        "memory/bigint-growth",
        "memory/last-built-in",
        "loop/finally-continue",
        "loop/promise-chain",
        "stack/caught",
        "stack/while-output-is-read"
      })
  void chargesTheSameForAMemoryOrStackStopInEveryRun(String name)
      throws InterruptedException, ExecutionException {
    var charged = measure(name).stream().map(Counts::charged).distinct().toList();

    assertEquals(List.of(STATEMENT_LIMIT), charged);
  }

  /** Cold runs on new sandboxes, warm runs on the shared one and concurrent runs on it. */
  private static List<Counts> measure(String name) throws InterruptedException, ExecutionException {
    List<Counts> cold = new ArrayList<>();
    for (int run = 0; run < COLD_RUNS; run++) {
      try (var fresh = new StrategySandbox()) {
        cold.add(count(fresh, name));
      }
    }
    List<Counts> warm = new ArrayList<>();
    for (int run = 0; run < WARM_RUNS; run++) {
      warm.add(count(SANDBOX, name));
    }
    List<Counts> concurrent = new ArrayList<>();
    try (var callers = fixedPool(CONCURRENT_CALLERS, CONCURRENT_CALLS)) {
      Callable<Counts> call = () -> count(SANDBOX, name);
      for (Future<Counts> done : callers.invokeAll(Collections.nCopies(CONCURRENT_CALLS, call))) {
        concurrent.add(done.get());
      }
    }
    report(name, "cold", cold);
    report(name, "warm", warm);
    report(name, "concurrent", concurrent);
    return Stream.of(cold, warm, concurrent).flatMap(List::stream).toList();
  }

  private static Counts count(StrategySandbox runner, String name) throws InterruptedException {
    return Counts.of(runner.execute(fixture(name), input(), StrategyLimits.DEFAULT));
  }

  private static void report(String name, String kind, List<Counts> runs) {
    System.out.printf(
        "COUNT %s %s runs=%d raw=%s charged=%s%n",
        name, kind, runs.size(), range(runs, Counts::raw), range(runs, Counts::charged));
  }

  private static String range(List<Counts> runs, Function<Counts, Long> count) {
    var values = runs.stream().map(count).sorted().toList();
    return values.getFirst() + ".." + values.getLast();
  }
}
