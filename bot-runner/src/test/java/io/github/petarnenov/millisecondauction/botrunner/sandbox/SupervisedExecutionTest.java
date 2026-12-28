package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

// A timeout interrupts the supervisor, which cancels the call, so no call thread outlives a test.
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class SupervisedExecutionTest {

  private static final int ALLOCATION_LIMIT = 1 << 16;
  private static final int OVERSIZED_BLOCK = 1 << 20;

  private final ExecutionMeter meter = new ExecutionMeter(limits());
  private final CountDownLatch cancelled = new CountDownLatch(1);
  private final SupervisedExecution execution =
      new SupervisedExecution(meter, cancelled::countDown);

  @Test
  void cancelsACallThatAllocatesTooMuchWithoutRunningAStatement() throws InterruptedException {
    Callable<Integer> hog =
        () -> {
          meter.startAllocation();
          byte[] block = new byte[OVERSIZED_BLOCK];
          cancelled.await();
          return block.length;
        };

    assertEquals(OVERSIZED_BLOCK, run(hog));
    assertEquals(limits().statements(), meter.executedStatements());
  }

  @Test
  void rethrowsAnErrorOfTheCall() {
    var error = new AssertionError("broken call");
    Callable<Void> failing =
        () -> {
          throw error;
        };

    assertSame(error, assertThrows(AssertionError.class, () -> run(failing)));
  }

  @Test
  void wrapsACheckedExceptionOfTheCall() {
    var checked = new IOException("broken call");
    Callable<Void> failing =
        () -> {
          throw checked;
        };

    var thrown = assertThrows(IllegalStateException.class, () -> run(failing));

    assertSame(checked, thrown.getCause());
  }

  private <T> T run(Callable<T> call) throws InterruptedException {
    return execution.run(call, task -> Thread.ofPlatform().start(task));
  }

  private static StrategyLimits limits() {
    return new StrategyLimits(100, ALLOCATION_LIMIT, 1, 1, 1, 1);
  }
}
