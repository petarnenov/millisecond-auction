package io.github.petarnenov.millisecondauction.api.domain.strategy;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;

/** Source code that can be stored unchanged: no NUL and no unpaired surrogate. */
public record StrategyCode(String value) {

  public StrategyCode {
    if (value == null || value.codePoints().anyMatch(StrategyCode::isUnstorable)) {
      throw new InvalidStrategyException("code is missing or cannot be stored unchanged");
    }
  }

  public boolean exceedsSourceLimit() {
    return value.length() > StrategyLimits.DEFAULT.sourceLength();
  }

  public StrategySource source() {
    return new StrategySource(value);
  }

  private static boolean isUnstorable(int codePoint) {
    return codePoint == 0 || Character.getType(codePoint) == Character.SURROGATE;
  }
}
