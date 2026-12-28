package io.github.petarnenov.millisecondauction.engine.job;

public record Job(JobId id, int size, int deadline, long reward) {
  public Job {
    if (size < 1) {
      throw new IllegalArgumentException("A job needs at least one slice");
    }
    if (deadline < 1) {
      throw new IllegalArgumentException("A deadline is a round number, which starts at 1");
    }
    if (reward < 0) {
      throw new IllegalArgumentException("A reward cannot be negative");
    }
  }
}
