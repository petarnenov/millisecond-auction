package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

public record StrategyJob(int id, int remaining, int deadline, long reward) {
  public StrategyJob {
    if (id < 1 || remaining < 0 || deadline < 1) {
      throw new IllegalArgumentException("job id, remaining slices or deadline out of range");
    }
    if (reward < 0 || reward > StrategyInput.MAX_SAFE_INTEGER) {
      throw new IllegalArgumentException("job reward out of range");
    }
  }
}
