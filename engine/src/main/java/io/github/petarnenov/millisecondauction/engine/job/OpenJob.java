package io.github.petarnenov.millisecondauction.engine.job;

public record OpenJob(Job job, int remaining) {
  public OpenJob {
    if (remaining < 0 || remaining > job.size()) {
      throw new IllegalArgumentException("Remaining slices must be between 0 and the size");
    }
  }

  public static OpenJob of(Job job) {
    return new OpenJob(job, job.size());
  }

  public OpenJob advance(int slices) {
    return new OpenJob(job, remaining - slices);
  }

  public boolean isFinished() {
    return remaining == 0;
  }
}
