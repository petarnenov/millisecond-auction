package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import java.util.Objects;

public record StrategySource(String code) {
  public StrategySource {
    Objects.requireNonNull(code, "code");
  }
}
