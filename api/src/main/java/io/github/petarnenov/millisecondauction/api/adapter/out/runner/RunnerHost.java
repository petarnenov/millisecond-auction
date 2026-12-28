package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

/** Keeps one live runner process and replaces it after it died or was retired. */
public final class RunnerHost implements AutoCloseable {

  private final RunnerSettings settings;
  private RunnerProcess current;
  private boolean closed;

  public RunnerHost(RunnerSettings settings) {
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  /** A closed host starts nothing, so whoever asks it for a process has a void match. */
  synchronized RunnerProcess process() throws IOException, InterruptedException {
    if (closed) {
      throw new MatchVoidedException();
    }
    if (current != null && !current.isAlive()) {
      current.close();
      current = null;
    }
    if (current == null) {
      current = RunnerProcess.start(settings);
    }
    return current;
  }

  /** Forgets this very process before it dies, so that it is not handed out again. */
  void retire(RunnerProcess process) {
    synchronized (this) {
      if (current == process) {
        current = null;
      }
    }
    process.close();
  }

  @Override
  public void close() {
    takeLast().ifPresent(RunnerProcess::close);
  }

  private synchronized Optional<RunnerProcess> takeLast() {
    Optional<RunnerProcess> last = Optional.ofNullable(current);
    current = null;
    closed = true;
    return last;
  }
}
