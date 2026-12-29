package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.Map;

public interface DecisionPorts {
  /** The port of one match; it is not shared with another match. */
  DecisionPort open(Map<BotId, StrategySource> strategiesBySeat);
}
