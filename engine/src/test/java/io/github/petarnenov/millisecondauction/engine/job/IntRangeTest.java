package io.github.petarnenov.millisecondauction.engine.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IntRangeTest {
  private static final long SEED = 42;

  @ParameterizedTest
  @CsvSource({"-1, 1", "2, 1", "0, 2147483647"})
  void rejectsNegativeReversedAndTooWideRanges(int min, int max) {
    assertThrows(IllegalArgumentException.class, () -> new IntRange(min, max));
  }

  @Test
  void drawsTheOnlyValueOfASingleValueRange() {
    assertEquals(7, new IntRange(7, 7).draw(new Random(SEED)));
  }

  @Test
  void drawsBothEndsAndNothingOutside() {
    var range = new IntRange(3, 5);
    var random = new Random(SEED);
    var drawn = new java.util.TreeSet<Integer>();
    for (int i = 0; i < 200; i++) {
      drawn.add(range.draw(random));
    }
    assertEquals(java.util.Set.of(3, 4, 5), drawn);
  }

  @Test
  void acceptsTheWidestRange() {
    int drawn = new IntRange(0, Integer.MAX_VALUE - 1).draw(new Random(SEED));
    assertTrue(drawn >= 0);
  }
}
