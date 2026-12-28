package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import com.sun.management.ThreadMXBean;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import java.lang.management.ManagementFactory;
import java.util.concurrent.atomic.AtomicReference;
import org.graalvm.polyglot.PolyglotException;

/**
 * Meters one call. The first exceeded limit is recorded and every later statement fails again,
 * because the strategy can catch the failure.
 */
final class ExecutionMeter {

  private enum Limit {
    STATEMENTS,
    CALL_DEPTH,
    MEMORY,
    STACK
  }

  private static final class Halt extends RuntimeException {
    private static final long serialVersionUID = 1L;

    Halt() {
      super("limit exceeded", null, false, false);
    }
  }

  private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
  private static final long NOT_STARTED = -1;

  private final StrategyLimits limits;
  private final AtomicReference<Limit> exceeded = new AtomicReference<>();
  private volatile long allocationStart = NOT_STARTED;
  private long statements;
  private int depth;
  private boolean errorLeftStrategy;

  ExecutionMeter(StrategyLimits limits) {
    this.limits = limits;
  }

  /** Called by the executing thread before it does any work for the call. */
  void startAllocation() {
    allocationStart = THREADS.getCurrentThreadAllocatedBytes();
  }

  void countStatement() {
    haltIfExceeded();
    if (statements >= limits.statements()) {
      halt(Limit.STATEMENTS);
    }
    statements++;
  }

  void enterFunction() {
    haltIfExceeded();
    depth++;
    if (depth > limits.callDepth()) {
      halt(Limit.CALL_DEPTH);
    }
  }

  void leaveFunction(PolyglotException error) {
    depth--;
    observe(error);
    if (error != null && depth == 0) {
      errorLeftStrategy = true;
    }
  }

  /** Records an exhausted stack or heap that the engine reports as an error of the script. */
  void observe(PolyglotException error) {
    if (error != null && isExhaustion(error)) {
      stackExhausted();
    }
  }

  void stackExhausted() {
    record(Limit.STACK);
  }

  void outOfMemory() {
    record(Limit.MEMORY);
  }

  void checkAllocation() {
    checkAllocated(THREADS.getCurrentThreadAllocatedBytes());
  }

  void checkAllocationOf(Thread thread) {
    checkAllocated(THREADS.getThreadAllocatedBytes(thread.threadId()));
  }

  void forgetEscapedError() {
    errorLeftStrategy = false;
  }

  boolean errorLeftStrategy() {
    return errorLeftStrategy;
  }

  boolean isExceeded() {
    return exceeded.get() != null;
  }

  long countAtStop() {
    return statements;
  }

  /** Memory and stack stops vary in where they hit, so they are charged the whole limit. */
  long executedStatements() {
    Limit limit = exceeded.get();
    return limit == Limit.MEMORY || limit == Limit.STACK ? limits.statements() : statements;
  }

  private void checkAllocated(long allocated) {
    long start = allocationStart;
    if (start != NOT_STARTED && allocated - start > limits.allocatedBytes()) {
      record(Limit.MEMORY);
    }
  }

  private void haltIfExceeded() {
    checkAllocation();
    if (isExceeded()) {
      throw new Halt();
    }
  }

  private void halt(Limit limit) {
    record(limit);
    throw new Halt();
  }

  private void record(Limit limit) {
    exceeded.compareAndSet(null, limit);
  }

  private static boolean isExhaustion(PolyglotException error) {
    if (error.isResourceExhausted()) {
      return true;
    }
    // The engine also reports an exhausted stack as a script error that only its text identifies.
    String message = error.getMessage();
    return message != null
        && (message.contains("Maximum call stack size exceeded")
            || message.contains("nested that deep"));
  }
}
