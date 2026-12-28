package io.github.petarnenov.millisecondauction.engine.bot;

import io.github.petarnenov.millisecondauction.engine.job.JobId;

/** A bid as the strategy returned it: the job and the price are not checked yet. */
public record Bid(JobId job, long price) {}
