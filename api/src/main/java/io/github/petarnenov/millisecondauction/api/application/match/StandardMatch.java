package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.match.Economy;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;

/** The format and economy of every match; the caller chooses the bots, the seed and the fee. */
final class StandardMatch {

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

  private StandardMatch() {}

  static MatchConfiguration configuration(int bots, long seed, ThinkingFeeRate thinkingFeeRate) {
    return new MatchConfiguration(
        new MatchFormat(bots, CORES, ROUNDS, VIRTUAL_MILLIS_PER_SLICE),
        new Economy(STARTING_CREDITS, RESERVE_PRICE, thinkingFeeRate),
        new JobStreamSettings(ROUNDS_BETWEEN_JOBS, JOB_SIZE, JOB_SLACK, REWARD_PER_SLICE),
        seed);
  }
}
