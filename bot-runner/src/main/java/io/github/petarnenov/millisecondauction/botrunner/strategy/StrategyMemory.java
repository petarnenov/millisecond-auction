package io.github.petarnenov.millisecondauction.botrunner.strategy;

import java.util.Objects;

public record StrategyMemory(String json) {
  public static final StrategyMemory NONE = new StrategyMemory("null");

  public StrategyMemory {
    Objects.requireNonNull(json, "json");
  }
}
