package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

/** Keeps one live runner and replaces it after it died or was retired. */
public final class RunnerHost implements AutoCloseable {

  private final RunnerStarter starter;
  private Runner current;
  private boolean closed;

  public RunnerHost(RunnerStarter starter) {
    this.starter = Objects.requireNonNull(starter, "starter");
  }

  /** A closed host starts nothing, so whoever asks it for a runner has a void match. */
  synchronized Runner process() throws IOException, InterruptedException {
    if (closed) {
      throw new MatchVoidedException();
    }
    if (current != null && !current.isAlive()) {
      current.close();
      current = null;
    }
    if (current == null) {
      current = starter.start();
    }
    return current;
  }

  /** Forgets this very runner before it dies, so that it is not handed out again. */
  void retire(Runner runner) {
    synchronized (this) {
      if (current == runner) {
        current = null;
      }
    }
    runner.close();
  }

  @Override
  public void close() {
    takeLast().ifPresent(Runner::close);
  }

  private synchronized Optional<Runner> takeLast() {
    Optional<Runner> last = Optional.ofNullable(current);
    current = null;
    closed = true;
    return last;
  }
}
