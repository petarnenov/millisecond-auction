package io.github.petarnenov.millisecondauction.botrunner.strategy;

import java.util.Objects;

public record StrategySource(String code) {
  public StrategySource {
    Objects.requireNonNull(code, "code");
  }
}
