package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class StrategyMemoryTest {

  @Test
  void isTheJsonNullWhenTheBotCarriesNothing() {
    assertEquals("null", StrategyMemory.NONE.json());
  }

  @Test
  void refusesAMissingText() {
    assertThrows(NullPointerException.class, () -> new StrategyMemory(null));
  }
}
