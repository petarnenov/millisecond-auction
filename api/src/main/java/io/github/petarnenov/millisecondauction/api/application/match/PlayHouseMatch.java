package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.loop.MatchLoop;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Plays one seeded match between the house bots, one seat each in their declared order. */
public final class PlayHouseMatch {

  private final DecisionPorts decisionPorts;

  public PlayHouseMatch(DecisionPorts decisionPorts) {
    this.decisionPorts = Objects.requireNonNull(decisionPorts, "decisionPorts");
  }

  public EventLog play(long seed, ThinkingFeeRate thinkingFeeRate) {
    MatchLoop loop = new MatchLoop(decisionPorts.open(strategiesBySeat()));
    MatchConfiguration configuration =
        StandardMatch.configuration(HouseBot.values().length, seed, thinkingFeeRate);
    // The ID is part of the log, so it follows from the seed.
    return loop.play(new MatchId(new UUID(0, seed)), configuration);
  }

  private static Map<BotId, StrategySource> strategiesBySeat() {
    Map<BotId, StrategySource> strategies = new LinkedHashMap<>();
    for (HouseBot bot : HouseBot.values()) {
      strategies.put(new BotId(strategies.size() + 1), bot.source());
    }
    return strategies;
  }
}
