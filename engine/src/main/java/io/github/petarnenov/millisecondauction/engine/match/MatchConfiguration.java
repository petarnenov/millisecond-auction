package io.github.petarnenov.millisecondauction.engine.match;

import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;

public record MatchConfiguration(
    MatchFormat format, Economy economy, JobStreamSettings jobs, long seed) {}
