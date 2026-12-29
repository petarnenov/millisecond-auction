package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.github.petarnenov.millisecondauction.api.application.match.ScheduledMatch;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.engine.event.EngineVersion;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.match.Economy;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import java.util.UUID;

/** Every input of a match, so that it can be played again after a default changes. */
@MappedEntity("matches")
record MatchRow(
    @Id UUID id,
    MatchStatus status,
    int engineVersion,
    long seed,
    long feeCredits,
    long feeInstructions,
    int cores,
    int rounds,
    int virtualMillisPerSlice,
    long startingCredits,
    long reservePrice,
    int roundsBetweenJobs,
    int sizeMin,
    int sizeMax,
    int slackMin,
    int slackMax,
    int rewardMin,
    int rewardMax) {

  static MatchRow running(ScheduledMatch match) {
    MatchConfiguration configuration = match.configuration();
    MatchFormat format = configuration.format();
    Economy economy = configuration.economy();
    JobStreamSettings jobs = configuration.jobs();
    return new MatchRow(
        match.id().value(),
        MatchStatus.RUNNING,
        EngineVersion.CURRENT.number(),
        configuration.seed(),
        economy.thinkingFeeRate().credits(),
        economy.thinkingFeeRate().instructions(),
        format.cores(),
        format.rounds(),
        format.virtualMillisPerSlice(),
        economy.startingCredits(),
        economy.reservePrice(),
        jobs.roundsBetweenJobs(),
        jobs.size().min(),
        jobs.size().max(),
        jobs.slack().min(),
        jobs.slack().max(),
        jobs.rewardPerSlice().min(),
        jobs.rewardPerSlice().max());
  }
}
