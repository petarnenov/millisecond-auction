package io.github.petarnenov.millisecondauction.engine.match;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MatchFormatTest {
  @Test
  void theDefaultMatchHasEightBotsFourCoresFiveHundredRoundsAndTenMillisecondSlices() {
    assertEquals(new MatchFormat(8, 4, 500, 10), MatchFormat.DEFAULT);
  }

  @ParameterizedTest
  @ValueSource(ints = {2, 8})
  void acceptsTwoToEightBots(int bots) {
    assertDoesNotThrow(() -> new MatchFormat(bots, 1, 1, 1));
  }

  @ParameterizedTest
  @CsvSource({"1, 1, 1, 1", "9, 1, 1, 1", "2, 0, 1, 1", "2, 1, 0, 1", "2, 1, 1, 0"})
  void rejectsAnInvalidFormat(int bots, int cores, int rounds, int millis) {
    assertThrows(
        IllegalArgumentException.class, () -> new MatchFormat(bots, cores, rounds, millis));
  }
}
