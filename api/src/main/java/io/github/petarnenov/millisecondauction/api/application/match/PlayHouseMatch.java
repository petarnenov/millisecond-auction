package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.loop.MatchLoop;
import io.github.petarnenov.millisecondauction.engine.match.Economy;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Plays one seeded match between the house bots, one seat each in their declared order. */
public final class PlayHouseMatch {

  private static final int CORES = 4;
  private static final int ROUNDS = 500;
  private static final int VIRTUAL_MILLIS_PER_SLICE = 10;

  // Provisional: INTENT gives no numbers for the economy of a match.
  private static final long STARTING_CREDITS = 1_000;
  private static final long RESERVE_PRICE = 1;
  private static final int ROUNDS_BETWEEN_JOBS = 2;
  private static final IntRange JOB_SIZE = new IntRange(2, 6);
  private static final IntRange JOB_SLACK = new IntRange(2, 8);
  private static final IntRange REWARD_PER_SLICE = new IntRange(5, 20);

  private final DecisionPorts decisionPorts;

  public PlayHouseMatch(DecisionPorts decisionPorts) {
    this.decisionPorts = Objects.requireNonNull(decisionPorts, "decisionPorts");
  }

  public EventLog play(long seed, ThinkingFeeRate thinkingFeeRate) {
    MatchLoop loop = new MatchLoop(decisionPorts.open(strategiesBySeat()));
    // The ID is part of the log, so it follows from the seed.
    return loop.play(new MatchId(new UUID(0, seed)), configuration(seed, thinkingFeeRate));
  }

  private static Map<BotId, StrategySource> strategiesBySeat() {
    Map<BotId, StrategySource> strategies = new LinkedHashMap<>();
    for (HouseBot bot : HouseBot.values()) {
      strategies.put(new BotId(strategies.size() + 1), bot.source());
    }
    return strategies;
  }

  private static MatchConfiguration configuration(long seed, ThinkingFeeRate thinkingFeeRate) {
    return new MatchConfiguration(
        new MatchFormat(HouseBot.values().length, CORES, ROUNDS, VIRTUAL_MILLIS_PER_SLICE),
        new Economy(STARTING_CREDITS, RESERVE_PRICE, thinkingFeeRate),
        new JobStreamSettings(ROUNDS_BETWEEN_JOBS, JOB_SIZE, JOB_SLACK, REWARD_PER_SLICE),
        seed);
  }
}
