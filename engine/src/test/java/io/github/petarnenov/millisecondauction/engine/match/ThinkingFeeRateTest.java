package io.github.petarnenov.millisecondauction.engine.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ThinkingFeeRateTest {
  @ParameterizedTest(name = "{0} per {1}, {2} executed -> {3}")
  @CsvSource({
    "1, 100, 500, 5",
    "1, 100, 501, 6",
    "1, 100, 1, 1",
    "3, 100, 1000, 30",
    "0, 100, 1000, 0",
    "5, 100, 0, 0",
    "1000, 1000, 9223372036854775807, 9223372036854775807",
    "2, 4, 9223372036854775806, 4611686018427387903",
    "9223372036854775807, 1, 9223372036854775807, 9223372036854775807",
    "2, 1, 9223372036854775807, 9223372036854775807",
  })
  void chargesTheRatioRoundedUpAndSaturated(
      long credits, long instructions, long executed, long fee) {
    assertEquals(fee, new ThinkingFeeRate(credits, instructions).feeFor(executed));
  }

  @ParameterizedTest
  @CsvSource({"-1, 1", "1, 0", "1, -1"})
  void rejectsAnInvalidRatio(long credits, long instructions) {
    assertThrows(IllegalArgumentException.class, () -> new ThinkingFeeRate(credits, instructions));
  }
}
