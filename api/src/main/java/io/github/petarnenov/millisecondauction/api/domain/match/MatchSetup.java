package io.github.petarnenov.millisecondauction.api.domain.match;

import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** What a player chooses for a match. The position of a strategy version is its seat. */
public record MatchSetup(List<UUID> strategyVersionIds, long seed, ThinkingFeeRate thinkingFee) {

  private static final int MIN_BOTS = 2;
  private static final int MAX_BOTS = 8;
  // A JavaScript client changes a larger integer, and could not repeat the match.
  private static final long MAX_SAFE_INTEGER = (1L << 53) - 1;

  public MatchSetup {
    if (strategyVersionIds == null || strategyVersionIds.stream().anyMatch(Objects::isNull)) {
      throw new InvalidMatchException("a strategy version is missing");
    }
    strategyVersionIds = List.copyOf(strategyVersionIds);
    if (strategyVersionIds.size() < MIN_BOTS || strategyVersionIds.size() > MAX_BOTS) {
      throw new InvalidMatchException("the number of bots is out of range");
    }
    requireSafeSeed(seed);
    Objects.requireNonNull(thinkingFee, "thinkingFee");
  }

  public static void requireSafeSeed(long seed) {
    requireWithin(seed, -MAX_SAFE_INTEGER);
  }

  public static ThinkingFeeRate thinkingFee(long credits, long instructions) {
    requireWithin(credits, 0);
    requireWithin(instructions, 1);
    return new ThinkingFeeRate(credits, instructions);
  }

  private static void requireWithin(long value, long minimum) {
    if (value < minimum || value > MAX_SAFE_INTEGER) {
      throw new InvalidMatchException("a number is out of range");
    }
  }
}
