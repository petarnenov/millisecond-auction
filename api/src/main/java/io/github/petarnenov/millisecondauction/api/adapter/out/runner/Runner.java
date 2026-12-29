package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.io.IOException;

/** A runner that is ready for calls. */
public interface Runner extends AutoCloseable {

  StrategyResult exchange(DecisionRequest request) throws IOException;

  boolean isAlive();

  /** Ends the runner, which ends every call that still waits for it; safe to repeat. */
  @Override
  void close();
}
