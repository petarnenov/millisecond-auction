package io.github.petarnenov.millisecondauction.engine.match;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EconomyTest {
  private static final ThinkingFeeRate RATE = new ThinkingFeeRate(1, 100);

  @Test
  void acceptsTheSmallestBalanceAndReserve() {
    assertDoesNotThrow(() -> new Economy(1, 0, RATE));
  }

  @ParameterizedTest
  @CsvSource({"0, 0", "1, -1"})
  void rejectsNoStartingCreditsAndANegativeReserve(long credits, long reserve) {
    assertThrows(IllegalArgumentException.class, () -> new Economy(credits, reserve, RATE));
  }
}
