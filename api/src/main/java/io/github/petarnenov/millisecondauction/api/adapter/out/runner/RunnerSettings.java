package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * How to start a runner: an absolute command, to which the socket path is appended, the directory
 * that holds the private directory of the socket, and where the error output of the runner goes. A
 * socket path has a limit of about 104 characters.
 */
public record RunnerSettings(
    List<String> command, Path runtimeDirectory, Duration startTimeout, Redirect errorOutput)
    implements RunnerStarter {

  public static final Duration DEFAULT_START_TIMEOUT = Duration.ofSeconds(10);

  public RunnerSettings {
    command = List.copyOf(command);
    Objects.requireNonNull(runtimeDirectory, "runtimeDirectory");
    Objects.requireNonNull(startTimeout, "startTimeout");
    Objects.requireNonNull(errorOutput, "errorOutput");
    if (command.isEmpty() || !startTimeout.isPositive()) {
      throw new IllegalArgumentException("a command and a positive start timeout are needed");
    }
  }

  public RunnerSettings(List<String> command, Path runtimeDirectory, Duration startTimeout) {
    this(command, runtimeDirectory, startTimeout, Redirect.INHERIT);
  }

  public RunnerSettings(List<String> command, Path runtimeDirectory) {
    this(command, runtimeDirectory, DEFAULT_START_TIMEOUT);
  }

  @Override
  public Runner start() throws IOException, InterruptedException {
    return RunnerProcess.start(this);
  }
}
