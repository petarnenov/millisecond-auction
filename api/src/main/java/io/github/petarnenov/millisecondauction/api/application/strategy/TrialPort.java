package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import java.util.Optional;

/** A decision port that also says why a strategy did not answer. */
public interface TrialPort extends DecisionPort {

  /** Why the last answer of the bot was a failure; empty when it was not one. */
  Optional<StrategyFailure> failureOf(BotId bot);
}
