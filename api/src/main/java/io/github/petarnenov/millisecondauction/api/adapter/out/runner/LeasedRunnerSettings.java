package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

/**
 * How to reach a runner that something else starts: the directory with its socket for calls and its
 * socket for the lease. A socket path has a limit of about 104 characters.
 */
public record LeasedRunnerSettings(Path directory, Duration startTimeout) implements RunnerStarter {

  private static final String CALLS_SOCKET = "calls.sock";
  private static final String LEASE_SOCKET = "lease.sock";

  public LeasedRunnerSettings {
    Objects.requireNonNull(directory, "directory");
    Objects.requireNonNull(startTimeout, "startTimeout");
    if (!startTimeout.isPositive()) {
      throw new IllegalArgumentException("a positive start timeout is needed");
    }
  }

  public LeasedRunnerSettings(Path directory) {
    this(directory, RunnerSettings.DEFAULT_START_TIMEOUT);
  }

  @Override
  public Runner start() throws IOException, InterruptedException {
    return LeasedRunner.start(this);
  }

  Path callsSocket() {
    return directory.resolve(CALLS_SOCKET);
  }

  Path leaseSocket() {
    return directory.resolve(LEASE_SOCKET);
  }
}
