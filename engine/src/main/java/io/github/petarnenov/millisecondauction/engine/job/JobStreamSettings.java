package io.github.petarnenov.millisecondauction.engine.job;

import java.util.Random;

public record JobStreamSettings(
    int roundsBetweenJobs, IntRange size, IntRange slack, IntRange rewardPerSlice) {
  public JobStreamSettings {
    if (roundsBetweenJobs < 1) {
      throw new IllegalArgumentException("Jobs arrive at least one round apart");
    }
    if (size.min() < 1) {
      throw new IllegalArgumentException("A job needs at least one slice");
    }
  }

  Job drawJob(JobId id, int arrival, Random random) {
    int drawnSize = size.draw(random);
    int drawnSlack = slack.draw(random);
    long drawnReward = rewardPerSlice.draw(random);
    int deadline = Math.toIntExact((long) arrival + drawnSize - 1 + drawnSlack);
    return new Job(id, drawnSize, deadline, drawnSize * drawnReward);
  }
}
