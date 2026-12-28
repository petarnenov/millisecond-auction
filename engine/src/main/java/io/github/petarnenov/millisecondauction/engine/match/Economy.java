package io.github.petarnenov.millisecondauction.engine.match;

public record Economy(long startingCredits, long reservePrice, ThinkingFeeRate thinkingFeeRate) {
  public Economy {
    if (startingCredits < 1) {
      throw new IllegalArgumentException("A bot starts with at least one credit");
    }
    if (reservePrice < 0) {
      throw new IllegalArgumentException("A reserve price cannot be negative");
    }
  }
}
