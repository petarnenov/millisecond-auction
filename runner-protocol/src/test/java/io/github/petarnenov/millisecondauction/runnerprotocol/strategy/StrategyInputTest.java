package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class StrategyInputTest {

  private static final long MAX = StrategyInput.MAX_SAFE_INTEGER;

  @Test
  void acceptsTheBoundaryValues() {
    assertDoesNotThrow(() -> input(1, 0, 1, OptionalLong.of(0)));
    assertDoesNotThrow(() -> input(1, MAX, 1, OptionalLong.of(MAX)));
    assertDoesNotThrow(() -> new StrategyJob(1, 0, 1, 0));
    assertDoesNotThrow(() -> new StrategyJob(1, 0, 1, MAX));
  }

  @ParameterizedTest
  @CsvSource({"0,0,1", "1,0,0", "1,-1,1", "1,9007199254740992,1"})
  void refusesAValueOutOfRange(int round, long credits, int cores) {
    assertThrows(
        IllegalArgumentException.class, () -> input(round, credits, cores, OptionalLong.empty()));
  }

  @ParameterizedTest
  @ValueSource(longs = {-1, MAX + 1})
  void refusesAClearingPriceOutOfRange(long price) {
    assertThrows(IllegalArgumentException.class, () -> input(1, 0, 1, OptionalLong.of(price)));
  }

  @ParameterizedTest
  @CsvSource({"0,0,1,0", "1,-1,1,0", "1,0,0,0", "1,0,1,-1", "1,0,1,9007199254740992"})
  void refusesAJobOutOfRange(int id, int remaining, int deadline, long reward) {
    assertThrows(
        IllegalArgumentException.class, () -> new StrategyJob(id, remaining, deadline, reward));
  }

  @Test
  void refusesMissingParts() {
    var none = StrategyMemory.NONE;

    assertThrows(
        NullPointerException.class,
        () -> new StrategyInput(1, 0, 1, null, OptionalLong.empty(), none));
    assertThrows(
        NullPointerException.class, () -> new StrategyInput(1, 0, 1, List.of(), null, none));
    assertThrows(
        NullPointerException.class,
        () -> new StrategyInput(1, 0, 1, List.of(), OptionalLong.empty(), null));
    assertThrows(NullPointerException.class, () -> new StrategySource(null));
  }

  @Test
  void keepsItsOwnCopyOfTheJobs() {
    var jobs = new ArrayList<>(List.of(new StrategyJob(1, 1, 1, 1)));
    var input = new StrategyInput(1, 0, 1, jobs, OptionalLong.empty(), StrategyMemory.NONE);

    jobs.clear();

    assertEquals(List.of(new StrategyJob(1, 1, 1, 1)), input.jobs());
  }

  private static StrategyInput input(int round, long credits, int cores, OptionalLong price) {
    return new StrategyInput(round, credits, cores, List.of(), price, StrategyMemory.NONE);
  }
}
