package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Inputs, strategies and assertions of the sandbox tests. */
final class SandboxTestSupport {

  static final long STATEMENT_LIMIT = StrategyLimits.DEFAULT.statements();

  private SandboxTestSupport() {}

  static StrategyInput input() {
    return inputWithMemory(StrategyMemory.NONE.json());
  }

  static StrategyInput inputWithMemory(String memory) {
    return new StrategyInput(
        1,
        100,
        2,
        List.of(new StrategyJob(7, 4, 6, 200)),
        OptionalLong.empty(),
        new StrategyMemory(memory));
  }

  static StrategySource decideBody(String body) {
    return new StrategySource("export function decide(input) { " + body + " }");
  }

  /** A strategy from the test resources; it runs only inside the sandbox. */
  static StrategySource fixture(String name) {
    String path = "/strategies/" + name + ".js";
    try (InputStream stream = SandboxTestSupport.class.getResourceAsStream(path)) {
      Objects.requireNonNull(stream, path);
      return new StrategySource(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }

  static StrategyResult decide(StrategySandbox sandbox, StrategySource source)
      throws InterruptedException {
    return sandbox.decide(source, input(), StrategyLimits.DEFAULT);
  }

  static StrategyResult.Decided decided(StrategySandbox sandbox, StrategySource source)
      throws InterruptedException {
    return assertInstanceOf(StrategyResult.Decided.class, decide(sandbox, source));
  }

  static void assertMemory(StrategySandbox sandbox, String expectedJson, StrategySource source)
      throws InterruptedException {
    assertEquals(new StrategyMemory(expectedJson), decided(sandbox, source).memory());
  }

  static void assertFailure(
      StrategySandbox sandbox, StrategyFailure expected, StrategySource source)
      throws InterruptedException {
    var failed = assertInstanceOf(StrategyResult.Failed.class, decide(sandbox, source));
    assertEquals(expected, failed.reason());
  }

  static StrategyResult.Failed stoppedWithTheWholeCharge() {
    return new StrategyResult.Failed(StrategyFailure.LIMIT_EXCEEDED, STATEMENT_LIMIT);
  }

  static ExecutorService fixedPool(int threads, int queuedCalls) {
    return new ThreadPoolExecutor(
        threads, threads, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(queuedCalls));
  }
}
