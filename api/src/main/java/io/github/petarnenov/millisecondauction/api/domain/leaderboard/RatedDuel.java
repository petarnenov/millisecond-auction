package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import java.util.List;
import java.util.UUID;

/** A finished match of a tournament; the first version had seat 1. */
public record RatedDuel(
    UUID tournamentId, StrategyVersion first, StrategyVersion second, Standings standings) {

  private static final BotId FIRST_SEAT = new BotId(1);
  private static final double WIN = 1;
  private static final double DRAW = 0.5;
  private static final double LOSS = 0;

  double firstScore() {
    List<BotId> leaders = standings.leaders();
    // Two leaders share the credits, and none means that both are bankrupt.
    if (leaders.size() != 1) {
      return DRAW;
    }
    return leaders.contains(FIRST_SEAT) ? WIN : LOSS;
  }
}
