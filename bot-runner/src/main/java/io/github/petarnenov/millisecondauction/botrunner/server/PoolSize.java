package io.github.petarnenov.millisecondauction.botrunner.server;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;

/** How many strategy calls run at once. */
public record PoolSize(int threads) {

  // The heap the runner itself keeps; each running call may allocate its whole limit on top.
  private static final long RESERVED_HEAP_BYTES = 256L << 20;

  public PoolSize {
    if (threads < 1) {
      throw new IllegalArgumentException("a pool needs at least one thread");
    }
  }

  public static PoolSize of(int processors, long maxHeapBytes) {
    long fitting = (maxHeapBytes - RESERVED_HEAP_BYTES) / StrategyLimits.DEFAULT.allocatedBytes();
    if (fitting < 1) {
      throw new IllegalStateException("the bot runner needs at least 512 MB of heap");
    }
    return new PoolSize((int) Math.min(processors, fitting));
  }
}
