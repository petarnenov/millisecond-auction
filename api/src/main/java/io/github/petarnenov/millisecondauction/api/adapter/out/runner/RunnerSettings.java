package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * How to start a runner: an absolute command, to which the socket path is appended, and the
 * directory that holds the private directory of the socket. A socket path has a limit of about 104
 * characters.
 */
public record RunnerSettings(List<String> command, Path runtimeDirectory, Duration startTimeout) {

  public static final Duration DEFAULT_START_TIMEOUT = Duration.ofSeconds(10);

  public RunnerSettings {
    command = List.copyOf(command);
    Objects.requireNonNull(runtimeDirectory, "runtimeDirectory");
    Objects.requireNonNull(startTimeout, "startTimeout");
    if (command.isEmpty() || !startTimeout.isPositive()) {
      throw new IllegalArgumentException("a command and a positive start timeout are needed");
    }
  }

  public RunnerSettings(List<String> command, Path runtimeDirectory) {
    this(command, runtimeDirectory, DEFAULT_START_TIMEOUT);
  }
}
