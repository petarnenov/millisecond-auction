package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StrategyResultTest {

  @Test
  void refusesANegativeStatementCount() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new StrategyResult.Decided(List.of(), StrategyMemory.NONE, -1));
    assertThrows(
        IllegalArgumentException.class,
        () -> new StrategyResult.Failed(StrategyFailure.EXCEPTION, -1));
  }

  @Test
  void refusesMissingParts() {
    assertThrows(NullPointerException.class, () -> new StrategyResult.Decided(List.of(), null, 0));
    assertThrows(
        NullPointerException.class, () -> new StrategyResult.Decided(null, StrategyMemory.NONE, 0));
    assertThrows(NullPointerException.class, () -> new StrategyResult.Failed(null, 0));
  }

  @Test
  void keepsItsOwnCopyOfTheBids() {
    var bids = new ArrayList<>(List.of(new StrategyBid(1, 2)));
    var decided = new StrategyResult.Decided(bids, StrategyMemory.NONE, 0);

    bids.clear();

    assertEquals(List.of(new StrategyBid(1, 2)), decided.bids());
  }
}
