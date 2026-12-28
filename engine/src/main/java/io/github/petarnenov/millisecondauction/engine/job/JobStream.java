package io.github.petarnenov.millisecondauction.engine.job;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

public final class JobStream {
  private final Map<Integer, Job> jobsByArrivalRound;

  private JobStream(Map<Integer, Job> jobsByArrivalRound) {
    this.jobsByArrivalRound = Map.copyOf(jobsByArrivalRound);
  }

  public static JobStream draw(JobStreamSettings settings, int rounds, Random random) {
    Map<Integer, Job> jobs = new HashMap<>();
    for (long arrival = 1; arrival <= rounds; arrival += settings.roundsBetweenJobs()) {
      JobId id = new JobId(jobs.size() + 1);
      int round = (int) arrival;
      jobs.put(round, settings.drawJob(id, round, random));
    }
    return new JobStream(jobs);
  }

  public Optional<Job> arrivingIn(int round) {
    return Optional.ofNullable(jobsByArrivalRound.get(round));
  }
}
