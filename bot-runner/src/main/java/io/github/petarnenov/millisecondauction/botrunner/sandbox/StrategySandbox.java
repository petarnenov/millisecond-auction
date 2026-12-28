package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadFactory;
import org.graalvm.polyglot.Engine;
import org.graalvm.polyglot.management.ExecutionListener;

/** Runs one strategy call at a time per caller; safe for concurrent calls. */
public final class StrategySandbox implements AutoCloseable {

  // Built-ins recurse over nested data; this holds the deepest nesting the statement limit allows.
  private static final long CALL_STACK_BYTES = 256L << 20;

  private final ScopedValue<ExecutionMeter> activeMeter = ScopedValue.newInstance();
  private final Engine engine;
  private final ThreadFactory callThreads =
      Thread.ofPlatform().daemon().name("strategy-", 0).stackSize(CALL_STACK_BYTES).factory();
  private final Set<Thread> calls = new HashSet<>();
  private boolean closed;

  public StrategySandbox() {
    this.engine = meteredEngine(activeMeter);
  }

  public StrategyResult decide(StrategySource source, StrategyInput input, StrategyLimits limits)
      throws InterruptedException {
    return execute(source, input, limits).result();
  }

  MeteredResult execute(StrategySource source, StrategyInput input, StrategyLimits limits)
      throws InterruptedException {
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(input, "input");
    Objects.requireNonNull(limits, "limits");
    ExecutionMeter meter = new ExecutionMeter(limits);
    StrategyCall call = new StrategyCall(engine, limits, meter);
    Callable<MeteredResult> metered =
        () -> ScopedValue.where(activeMeter, meter).call(() -> call.run(source, input));
    return new SupervisedExecution(meter, call::cancel).run(metered, this::launch);
  }

  /** Refused while a call thread is alive; an uncancellable one is freed only with the process. */
  @Override
  public synchronized void close() {
    if (closed) {
      return;
    }
    if (calls.stream().anyMatch(Thread::isAlive)) {
      throw new IllegalStateException("a strategy call is still running");
    }
    engine.close(true);
    closed = true;
  }

  private synchronized Thread launch(Runnable task) {
    if (closed) {
      throw new IllegalStateException("the sandbox is closed");
    }
    calls.removeIf(thread -> !thread.isAlive());
    Thread thread = callThreads.newThread(task);
    thread.start();
    calls.add(thread);
    return thread;
  }

  private static Engine meteredEngine(ScopedValue<ExecutionMeter> meter) {
    Engine engine = Engine.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build();
    ExecutionListener.newBuilder()
        .statements(true)
        .collectExceptions(true)
        .onEnter(event -> meter.get().countStatement())
        .onReturn(event -> meter.get().observe(event.getException()))
        .attach(engine);
    ExecutionListener.newBuilder()
        .roots(true)
        .collectExceptions(true)
        .onEnter(event -> meter.get().enterFunction())
        .onReturn(event -> meter.get().leaveFunction(event.getException()))
        .attach(engine);
    return engine;
  }
}
