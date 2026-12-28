package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;

public record StrategyInput(
    int round,
    long credits,
    int cores,
    List<StrategyJob> jobs,
    OptionalLong lastClearingPrice,
    StrategyMemory memory) {

  /** The largest integer a script holds exactly. */
  public static final long MAX_SAFE_INTEGER = (1L << 53) - 1;

  public StrategyInput {
    jobs = List.copyOf(jobs);
    Objects.requireNonNull(lastClearingPrice, "lastClearingPrice");
    Objects.requireNonNull(memory, "memory");
    if (round < 1 || cores < 1) {
      throw new IllegalArgumentException("round or cores out of range");
    }
    requireAmount(credits);
    lastClearingPrice.ifPresent(StrategyInput::requireAmount);
  }

  private static void requireAmount(long amount) {
    if (amount < 0 || amount > MAX_SAFE_INTEGER) {
      throw new IllegalArgumentException("credit amount out of range");
    }
  }
}
