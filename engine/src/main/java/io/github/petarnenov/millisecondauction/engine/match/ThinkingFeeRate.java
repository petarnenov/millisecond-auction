package io.github.petarnenov.millisecondauction.engine.match;

import java.math.BigInteger;

/** A price of {@code credits} for every {@code instructions} executed. */
public record ThinkingFeeRate(long credits, long instructions) {
  public ThinkingFeeRate {
    if (credits < 0) {
      throw new IllegalArgumentException("A fee cannot be negative");
    }
    if (instructions < 1) {
      throw new IllegalArgumentException("A fee rate covers at least one instruction");
    }
  }

  /** Rounds a fraction of a credit up and stops at {@link Long#MAX_VALUE}. */
  public long feeFor(long executedInstructions) {
    BigInteger divisor = BigInteger.valueOf(instructions);
    return BigInteger.valueOf(executedInstructions)
        .multiply(BigInteger.valueOf(credits))
        .add(divisor.subtract(BigInteger.ONE))
        .divide(divisor)
        .min(BigInteger.valueOf(Long.MAX_VALUE))
        .longValueExact();
  }
}
