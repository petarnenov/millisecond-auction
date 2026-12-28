package io.github.petarnenov.millisecondauction.engine.match;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import java.util.List;
import java.util.Optional;

/** The thinking fee is the amount really taken and the credits are those after the round. */
public record BotRoundResult(
    BotId bot,
    Optional<DecisionFailure> failure,
    List<JobId> completedJobs,
    List<JobId> missedJobs,
    long payment,
    long thinkingFee,
    long credits,
    boolean bankrupt) {
  public BotRoundResult {
    completedJobs = List.copyOf(completedJobs);
    missedJobs = List.copyOf(missedJobs);
  }
}
