package io.github.petarnenov.millisecondauction.engine.standings;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;

public record BotStanding(BotId bot, long credits, boolean bankrupt) {
  public BotStanding {
    if (credits < 0) {
      throw new IllegalArgumentException("Credits cannot be negative");
    }
  }

  BotStanding earn(long amount) {
    return new BotStanding(bot, Math.addExact(credits, amount), bankrupt);
  }

  BotStanding spend(long amount) {
    return new BotStanding(bot, Math.subtractExact(credits, amount), bankrupt);
  }

  BotStanding goBankrupt() {
    return new BotStanding(bot, credits, true);
  }
}
