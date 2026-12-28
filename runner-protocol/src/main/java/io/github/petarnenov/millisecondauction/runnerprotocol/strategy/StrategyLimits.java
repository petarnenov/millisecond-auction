package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

public record StrategyLimits(
    long statements,
    long allocatedBytes,
    int callDepth,
    int sourceLength,
    int bidsLength,
    int memoryLength) {

  public static final StrategyLimits DEFAULT =
      new StrategyLimits(100_000, 256L << 20, 1_000, 65_536, 16_384, 4_096);

  public StrategyLimits {
    if (statements < 1
        || allocatedBytes < 1
        || callDepth < 1
        || sourceLength < 1
        || bidsLength < 1
        || memoryLength < 1) {
      throw new IllegalArgumentException("every strategy limit must be positive");
    }
  }

  /** True when no value exceeds the same value of the ceiling. */
  public boolean isWithin(StrategyLimits ceiling) {
    return statements <= ceiling.statements
        && allocatedBytes <= ceiling.allocatedBytes
        && callDepth <= ceiling.callDepth
        && sourceLength <= ceiling.sourceLength
        && bidsLength <= ceiling.bidsLength
        && memoryLength <= ceiling.memoryLength;
  }
}
