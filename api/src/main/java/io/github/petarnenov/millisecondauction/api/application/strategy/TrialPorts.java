package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.Map;

public interface TrialPorts {
  /** The port of one trial; it is not shared with another trial. */
  TrialPort open(Map<BotId, StrategySource> strategiesBySeat);
}
