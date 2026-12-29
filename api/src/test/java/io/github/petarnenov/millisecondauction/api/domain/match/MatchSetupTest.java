package io.github.petarnenov.millisecondauction.api.domain.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MatchSetupTest {

  private static final long MAX_EXACT = 9_007_199_254_740_991L;
  private static final UUID VERSION = new UUID(1, 1);
  private static final ThinkingFeeRate FREE = new ThinkingFeeRate(0, 1);

  @ParameterizedTest
  @ValueSource(ints = {2, 8})
  void acceptsTwoToEightSeatsWithTheSameVersionMoreThanOnce(int bots) {
    var setup = new MatchSetup(Collections.nCopies(bots, VERSION), 1, FREE);

    assertEquals(bots, setup.strategyVersionIds().size());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 9})
  void refusesAnotherNumberOfBots(int bots) {
    var versions = Collections.nCopies(bots, VERSION);

    assertThrows(InvalidMatchException.class, () -> new MatchSetup(versions, 1, FREE));
  }

  @Test
  void refusesAMissingVersionOrList() {
    var withGap = Arrays.asList(VERSION, null);

    assertThrows(InvalidMatchException.class, () -> new MatchSetup(withGap, 1, FREE));
    assertThrows(InvalidMatchException.class, () -> new MatchSetup(null, 1, FREE));
  }

  @ParameterizedTest
  @ValueSource(longs = {-MAX_EXACT, 0, MAX_EXACT})
  void acceptsASeedThatScriptKeeps(long seed) {
    assertEquals(seed, new MatchSetup(List.of(VERSION, VERSION), seed, FREE).seed());
  }

  @ParameterizedTest
  @ValueSource(longs = {-MAX_EXACT - 1, MAX_EXACT + 1, Long.MIN_VALUE, Long.MAX_VALUE})
  void refusesASeedThatScriptWouldChange(long seed) {
    var versions = List.of(VERSION, VERSION);

    assertThrows(InvalidMatchException.class, () -> new MatchSetup(versions, seed, FREE));
  }

  @ParameterizedTest
  @CsvSource({"0, 1", "9007199254740991, 9007199254740991"})
  void acceptsTheFeeAtItsLimits(long credits, long instructions) {
    assertEquals(
        new ThinkingFeeRate(credits, instructions), MatchSetup.thinkingFee(credits, instructions));
  }

  @ParameterizedTest
  @CsvSource({"-1, 1", "9007199254740992, 1", "1, 0", "1, 9007199254740992"})
  void refusesAFeeBeyondItsLimits(long credits, long instructions) {
    assertThrows(InvalidMatchException.class, () -> MatchSetup.thinkingFee(credits, instructions));
  }
}
