package io.github.petarnenov.millisecondauction.engine.job;

import java.util.Random;

public record IntRange(int min, int max) {
  public IntRange {
    // The upper limit keeps the number of values within an int.
    if (min < 0 || max < min || max == Integer.MAX_VALUE) {
      throw new IllegalArgumentException("A range needs 0 <= min <= max < Integer.MAX_VALUE");
    }
  }

  public int draw(Random random) {
    // Only nextInt(bound) has a specified algorithm, so a seed gives the same values on every JDK.
    return min + random.nextInt(max - min + 1);
  }
}
