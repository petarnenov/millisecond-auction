package io.github.petarnenov.millisecondauction.api.configuration.runner;

import java.nio.file.Path;
import java.util.List;

/** The bot runner as installed: a directory of libraries, started with the Java of this process. */
public record InstalledRunner(Path libraries) {

  // Absolute, because the runner starts in a directory of its own.
  public InstalledRunner {
    libraries = libraries.toAbsolutePath();
  }

  public List<String> command() {
    return List.of(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "--enable-native-access=ALL-UNNAMED",
        "--sun-misc-unsafe-memory-access=allow",
        "-cp",
        libraries + "/*",
        "io.github.petarnenov.millisecondauction.botrunner.BotRunnerApplication");
  }
}
