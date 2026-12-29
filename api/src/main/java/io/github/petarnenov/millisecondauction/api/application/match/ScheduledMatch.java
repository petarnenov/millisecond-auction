package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A match that is stored and waits to be played; the sources are in seat order. */
public record ScheduledMatch(MatchId id, MatchSetup setup, List<StrategySource> sources) {

  public ScheduledMatch {
    sources = List.copyOf(sources);
  }

  public MatchConfiguration configuration() {
    return StandardMatch.configuration(sources.size(), setup.seed(), setup.thinkingFee());
  }

  Map<BotId, StrategySource> strategiesBySeat() {
    Map<BotId, StrategySource> strategies = new LinkedHashMap<>();
    for (StrategySource source : sources) {
      strategies.put(new BotId(strategies.size() + 1), source);
    }
    return strategies;
  }
}
