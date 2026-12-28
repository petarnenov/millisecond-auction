package io.github.petarnenov.millisecondauction.engine.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.job.JobId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DecisionTest {
  @Test
  void rejectsANegativeInstructionCountWithBids() {
    assertThrows(IllegalArgumentException.class, () -> new Decision.Bids(List.of(), -1));
  }

  @Test
  void rejectsANegativeInstructionCountOfAFailure() {
    assertThrows(
        IllegalArgumentException.class, () -> new Decision.Failed(DecisionFailure.EXCEPTION, -1));
  }

  @Test
  void keepsItsOwnCopyOfTheBids() {
    var bids = new ArrayList<>(List.of(new Bid(new JobId(1), 5)));
    var decision = new Decision.Bids(bids, 0);
    bids.clear();
    assertEquals(List.of(new Bid(new JobId(1), 5)), decision.bids());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejectsASeatBelowOne(int number) {
    assertThrows(IllegalArgumentException.class, () -> new BotId(number));
  }
}
