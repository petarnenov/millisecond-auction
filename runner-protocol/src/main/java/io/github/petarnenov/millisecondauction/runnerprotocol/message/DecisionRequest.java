package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.Objects;

/** One strategy call: what runs, what it sees and what it may use. */
public record DecisionRequest(StrategySource source, StrategyInput input, StrategyLimits limits) {
  public DecisionRequest {
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(input, "input");
    Objects.requireNonNull(limits, "limits");
  }
}
