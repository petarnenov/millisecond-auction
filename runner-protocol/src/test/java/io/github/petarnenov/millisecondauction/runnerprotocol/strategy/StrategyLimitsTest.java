package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StrategyLimitsTest {

  @Test
  void definesTheAcceptedDefaults() {
    assertEquals(
        new StrategyLimits(100_000, 268_435_456, 1_000, 65_536, 16_384, 4_096),
        StrategyLimits.DEFAULT);
  }

  @ParameterizedTest
  @CsvSource({
    "0,1,1,1,1,1",
    "1,0,1,1,1,1",
    "1,1,0,1,1,1",
    "1,1,1,0,1,1",
    "1,1,1,1,0,1",
    "1,1,1,1,1,0"
  })
  void refusesALimitThatIsNotPositive(
      long statements, long bytes, int depth, int source, int bids, int memory) {
    assertThrows(
        IllegalArgumentException.class,
        () -> new StrategyLimits(statements, bytes, depth, source, bids, memory));
  }

  @Test
  void isWithinACeilingThatNoValueExceeds() {
    var ceiling = new StrategyLimits(2, 2, 2, 2, 2, 2);

    assertTrue(ceiling.isWithin(ceiling));
    assertTrue(new StrategyLimits(1, 1, 1, 1, 1, 1).isWithin(ceiling));
  }

  @ParameterizedTest
  @CsvSource({
    "3,2,2,2,2,2",
    "2,3,2,2,2,2",
    "2,2,3,2,2,2",
    "2,2,2,3,2,2",
    "2,2,2,2,3,2",
    "2,2,2,2,2,3"
  })
  void isNotWithinACeilingThatOneValueExceeds(
      long statements, long bytes, int depth, int source, int bids, int memory) {
    var limits = new StrategyLimits(statements, bytes, depth, source, bids, memory);

    assertFalse(limits.isWithin(new StrategyLimits(2, 2, 2, 2, 2, 2)));
  }
}
