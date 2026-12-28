package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.STATEMENT_LIMIT;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.assertFailure;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.assertMemory;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decide;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decideBody;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decided;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.fixedPool;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.fixture;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.input;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.stoppedWithTheWholeCharge;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class SandboxLimitTest {

  @AutoClose private static final StrategySandbox SANDBOX = new StrategySandbox();

  private static final int REPETITIONS = 5;
  private static final int YIELDS = 5_000;
  private static final int REACTION_COUNT = 99_004;

  @ParameterizedTest
  @ValueSource(
      strings = {
        "while-empty",
        "for-empty",
        "for-increment",
        "do-while",
        "catches-the-stop",
        "generator",
        "iterator",
        "async",
        "proxy",
        "getter",
        "to-json",
        "top-level",
        "function-constructor",
        "eval",
        "built-in-iterator"
      })
  void stopsAnEndlessLoopAtTheStatementLimit(String name) throws InterruptedException {
    assertEquals(
        new MeteredResult(stoppedWithTheWholeCharge(), STATEMENT_LIMIT),
        SANDBOX.execute(fixture("loop/" + name), input(), StrategyLimits.DEFAULT));
  }

  // These allocate so much per statement that memory stops them first, at a varying raw count.
  @ParameterizedTest
  @ValueSource(strings = {"finally-continue", "promise-chain"})
  void stopsAnAllocatingEndlessLoopWithTheWholeCharge(String name) throws InterruptedException {
    assertEquals(stoppedWithTheWholeCharge(), decide(SANDBOX, fixture("loop/" + name)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"recursion/uncaught", "recursion/caught"})
  void stopsRecursionAtTheSameCountEveryTime(String name) throws InterruptedException {
    List<StrategyResult> results = new ArrayList<>();
    for (int run = 0; run < REPETITIONS; run++) {
      results.add(decide(SANDBOX, fixture(name)));
    }

    StrategyResult first = results.getFirst();
    assertEquals(
        new StrategyResult.Failed(StrategyFailure.LIMIT_EXCEEDED, first.executedStatements()),
        first);
    assertTrue(first.executedStatements() < STATEMENT_LIMIT, first.toString());
    assertEquals(List.of(first), results.stream().distinct().toList());
  }

  @Test
  void keepsTheCallDepthBalancedAcrossYields() throws InterruptedException {
    String yields =
        "function* g() { for (let i = 0; i < "
            + YIELDS
            + "; i++) yield i; }"
            + " for (const value of g()) {}";

    assertAll(
        () -> decided(SANDBOX, recursingAfter(yields, 900)),
        () ->
            assertFailure(SANDBOX, StrategyFailure.LIMIT_EXCEEDED, recursingAfter(yields, 1_100)));
  }

  @Test
  void keepsTheCallDepthBalancedAcrossAwaits() throws InterruptedException {
    assertAll(
        () -> decided(SANDBOX, recursingAfterAwaits(900)),
        () -> assertFailure(SANDBOX, StrategyFailure.LIMIT_EXCEEDED, recursingAfterAwaits(1_100)));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "caught",
        "swallowed-by-promise",
        "while-output-is-read",
        "thrown-call-stack-text",
        "thrown-nested-text"
      })
  void chargesTheWholeLimitForAnExhaustedStack(String name) throws InterruptedException {
    assertEquals(stoppedWithTheWholeCharge(), decide(SANDBOX, fixture("stack/" + name)));
  }

  @Test
  void continuesAtTheRealCountWhenABuiltInReactionExhaustsTheStack() throws InterruptedException {
    var metered =
        SANDBOX.execute(fixture("stack/built-in-reaction"), input(), StrategyLimits.DEFAULT);

    var decided = new StrategyResult.Decided(List.of(), StrategyMemory.NONE, REACTION_COUNT);
    assertEquals(new MeteredResult(decided, REACTION_COUNT), metered);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"array-fill", "array-from", "bigint-growth", "caught-in-loop", "last-built-in"})
  void stopsMemoryExhaustionWithTheWholeCharge(String name) throws InterruptedException {
    var metered = SANDBOX.execute(fixture("memory/" + name), input(), StrategyLimits.DEFAULT);

    assertEquals(stoppedWithTheWholeCharge(), metered.result());
    assertTrue(metered.countAtStop() < STATEMENT_LIMIT, metered.toString());
  }

  @Test
  void raisesACatchableRangeErrorForAHugeStringOrTypedArray() throws InterruptedException {
    assertMemory(SANDBOX, "[\"RangeError\",\"RangeError\"]", fixture("memory/block-limits-caught"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"string-limit-uncaught", "typed-array-limit-uncaught"})
  void reportsAnUncaughtBlockLimitAsAnException(String name) throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.EXCEPTION, fixture("memory/" + name));
  }

  @Test
  void stopsTwoHostileCallsRunningAtTheSameTime() throws InterruptedException, ExecutionException {
    try (var callers = fixedPool(2, 2)) {
      var loop = callers.submit(() -> decide(SANDBOX, fixture("loop/catches-the-stop")));
      var hog = callers.submit(() -> decide(SANDBOX, fixture("memory/caught-in-loop")));

      assertEquals(stoppedWithTheWholeCharge(), loop.get());
      assertEquals(stoppedWithTheWholeCharge(), hog.get());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"loop/catches-the-stop", "memory/array-fill", "stack/caught"})
  void servesTheNextCallAfterAStop(String name) throws InterruptedException {
    decide(SANDBOX, fixture(name));

    decided(SANDBOX, fixture("sample/intent"));
  }

  private static StrategySource recursingAfter(String statements, int depth) {
    return decideBody(
        "const down = n => n === 0 ? 0 : down(n - 1); "
            + statements
            + " down("
            + depth
            + "); return { bids: [] };");
  }

  private static StrategySource recursingAfterAwaits(int depth) {
    String awaits =
        "(async () => { for (let i = 0; i < "
            + YIELDS
            + "; i++) await i; down("
            + depth
            + "); })();";
    return decideBody(
        "const down = n => n === 0 ? 0 : down(n - 1); " + awaits + " return { bids: [] };");
  }
}
