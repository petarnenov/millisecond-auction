package io.github.petarnenov.millisecondauction.api.adapter.in.cli;

import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.Optional;

/** The arguments `<seed> <credits>/<instructions>`; empty when they are anything else. */
record HouseMatchArguments(long seed, ThinkingFeeRate thinkingFeeRate) {

  static Optional<HouseMatchArguments> parse(String... arguments) {
    if (arguments.length != 2) {
      return Optional.empty();
    }
    try {
      long seed = Long.parseLong(arguments[0]);
      return Optional.of(new HouseMatchArguments(seed, rate(arguments[1])));
    } catch (IllegalArgumentException invalid) {
      return Optional.empty();
    }
  }

  private static ThinkingFeeRate rate(String text) {
    String[] parts = text.split("/", -1);
    if (parts.length != 2) {
      throw new IllegalArgumentException("a rate has credits and instructions");
    }
    return new ThinkingFeeRate(Long.parseLong(parts[0]), Long.parseLong(parts[1]));
  }
}
