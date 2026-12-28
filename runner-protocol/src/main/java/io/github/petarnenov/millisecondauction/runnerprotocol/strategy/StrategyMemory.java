package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import java.util.Objects;

public record StrategyMemory(String json) {
  public static final StrategyMemory NONE = new StrategyMemory("null");

  public StrategyMemory {
    Objects.requireNonNull(json, "json");
  }
}
