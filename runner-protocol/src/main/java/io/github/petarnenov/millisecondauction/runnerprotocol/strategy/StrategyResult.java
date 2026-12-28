package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import java.util.List;
import java.util.Objects;

public sealed interface StrategyResult {

  long executedStatements();

  record Decided(List<StrategyBid> bids, StrategyMemory memory, long executedStatements)
      implements StrategyResult {
    public Decided {
      bids = List.copyOf(bids);
      Objects.requireNonNull(memory, "memory");
      requireCount(executedStatements);
    }
  }

  record Failed(StrategyFailure reason, long executedStatements) implements StrategyResult {
    public Failed {
      Objects.requireNonNull(reason, "reason");
      requireCount(executedStatements);
    }
  }

  private static void requireCount(long executedStatements) {
    if (executedStatements < 0) {
      throw new IllegalArgumentException("executed statements must not be negative");
    }
  }
}
