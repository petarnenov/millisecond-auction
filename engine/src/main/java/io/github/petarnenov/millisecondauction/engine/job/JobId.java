package io.github.petarnenov.millisecondauction.engine.job;

public record JobId(int number) {
  public JobId {
    if (number < 1) {
      throw new IllegalArgumentException("A job number starts at 1");
    }
  }
}
