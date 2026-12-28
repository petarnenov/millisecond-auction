package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Function;

/** Runs one call on its own thread and requests its cancellation once a limit is exceeded. */
final class SupervisedExecution {

  private static final Duration POLL_INTERVAL = Duration.ofMillis(1);

  private final ExecutionMeter meter;
  private final Runnable cancellation;

  /** The cancellation must return without waiting, because cancelling can block for ever. */
  SupervisedExecution(ExecutionMeter meter, Runnable cancellation) {
    this.meter = meter;
    this.cancellation = cancellation;
  }

  <T> T run(Callable<T> call, Function<Runnable, Thread> launcher) throws InterruptedException {
    FutureTask<T> task = new FutureTask<>(call);
    Thread thread = launcher.apply(task);
    try {
      supervise(thread);
    } catch (InterruptedException interrupted) {
      cancellation.run();
      throw interrupted;
    }
    return outcome(task);
  }

  private void supervise(Thread thread) throws InterruptedException {
    while (!meter.isExceeded()) {
      if (thread.join(POLL_INTERVAL)) {
        return;
      }
      meter.checkAllocationOf(thread);
    }
    cancellation.run();
    thread.join();
  }

  private static <T> T outcome(FutureTask<T> task) throws InterruptedException {
    try {
      return task.get();
    } catch (ExecutionException failed) {
      if (failed.getCause() instanceof RuntimeException cause) {
        throw cause;
      }
      if (failed.getCause() instanceof Error cause) {
        throw cause;
      }
      throw new IllegalStateException("the strategy call failed", failed.getCause());
    }
  }
}
