package io.github.petarnenov.millisecondauction.api.domain.strategy;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

/** The strategies the game brings itself. They run under the same limits as any other strategy. */
public enum HouseBot {
  GREEDY("Greedy"),
  SNIPER("Sniper"),
  MISER("Miser"),
  CHAOS("Chaos"),
  BROKER("Broker");

  private final StrategyName displayName;
  private final String resource;

  HouseBot(String displayName) {
    this.displayName = new StrategyName(displayName);
    this.resource = "/strategies/house/" + displayName.toLowerCase(Locale.ROOT) + ".js";
  }

  public StrategyName displayName() {
    return displayName;
  }

  public static boolean isNameOfOne(StrategyName name) {
    return Arrays.stream(values()).anyMatch(bot -> bot.displayName.equals(name));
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
