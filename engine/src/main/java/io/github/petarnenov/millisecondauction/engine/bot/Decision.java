package io.github.petarnenov.millisecondauction.engine.bot;

import java.util.List;

public sealed interface Decision permits Decision.Bids, Decision.Failed {
  long executedInstructions();

  private static void requireNotNegative(long executedInstructions) {
    if (executedInstructions < 0) {
      throw new IllegalArgumentException("An instruction count cannot be negative");
    }
  }

  record Bids(List<Bid> bids, long executedInstructions) implements Decision {
    public Bids {
      bids = List.copyOf(bids);
      requireNotNegative(executedInstructions);
    }
  }

  record Failed(DecisionFailure reason, long executedInstructions) implements Decision {
    public Failed {
      requireNotNegative(executedInstructions);
    }
  }
}
