package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;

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
import java.util.UUID;

/** A full match of two strategies with the jobs and economy of the prepared scenario. */
final class Duels {

  private static final long SEED = 20261228;

  private Duels() {}

  static EventLog play(
      RunnerHost host, ThinkingFeeRate rate, StrategySource first, StrategySource second) {
    var configuration =
        new MatchConfiguration(
            new MatchFormat(2, 4, 500, 10),
            new Economy(1_000, 1, rate),
            new JobStreamSettings(2, new IntRange(2, 6), new IntRange(2, 8), new IntRange(5, 20)),
            SEED);
    var port = new RunnerDecisionPort(host, bots(first, second));
    return new MatchLoop(port).play(new MatchId(new UUID(0, SEED)), configuration);
  }
}
