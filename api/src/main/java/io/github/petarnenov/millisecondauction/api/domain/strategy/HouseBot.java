package io.github.petarnenov.millisecondauction.api.domain.strategy;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** The strategies the game brings itself. They run under the same limits as any other strategy. */
public enum HouseBot {
  GREEDY("greedy"),
  SNIPER("sniper"),
  MISER("miser"),
  CHAOS("chaos");

  private final String resource;

  HouseBot(String name) {
    this.resource = "/strategies/house/" + name + ".js";
  }

  public StrategySource source() {
    try (InputStream code = HouseBot.class.getResourceAsStream(resource)) {
      Objects.requireNonNull(code, "a house bot without a source");
      return new StrategySource(new String(code.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}
