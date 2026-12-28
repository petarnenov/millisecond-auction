package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SandboxLimitsTest {

  @Test
  void definesTheAcceptedDefaults() {
    assertEquals(
        new SandboxLimits(100_000, 268_435_456, 1_000, 65_536, 16_384, 4_096),
        SandboxLimits.DEFAULT);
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
        () -> new SandboxLimits(statements, bytes, depth, source, bids, memory));
  }
}
