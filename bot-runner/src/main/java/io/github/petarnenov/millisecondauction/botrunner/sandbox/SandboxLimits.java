package io.github.petarnenov.millisecondauction.botrunner.sandbox;

public record SandboxLimits(
    long statements,
    long allocatedBytes,
    int callDepth,
    int sourceLength,
    int bidsLength,
    int memoryLength) {

  public static final SandboxLimits DEFAULT =
      new SandboxLimits(100_000, 256L << 20, 1_000, 65_536, 16_384, 4_096);

  public SandboxLimits {
    if (statements < 1
        || allocatedBytes < 1
        || callDepth < 1
        || sourceLength < 1
        || bidsLength < 1
        || memoryLength < 1) {
      throw new IllegalArgumentException("every sandbox limit must be positive");
    }
  }
}
