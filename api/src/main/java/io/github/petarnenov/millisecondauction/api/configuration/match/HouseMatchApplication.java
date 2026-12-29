package io.github.petarnenov.millisecondauction.api.configuration.match;

import io.github.petarnenov.millisecondauction.api.adapter.in.cli.HouseMatchCommand;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerHost;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerSettings;
import io.github.petarnenov.millisecondauction.api.application.match.PlayHouseMatch;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.slf4j.LoggerFactory;

/**
 * The command that plays a house match. It needs the system properties `botRunner.lib`, the
 * libraries of the installed bot runner, `houseMatch.logDirectory`, an existing directory, and
 * `logback.configurationFile=logback-house-match.xml`: without it Logback logs to standard output,
 * where failure causes would show next to the event log.
 */
public final class HouseMatchApplication {

  private static final int FAILED = 1;
  private static final String FAILED_TEXT = "house match: the match could not be played";

  private HouseMatchApplication() {}

  public static void main(String[] args) {
    System.exit(exitCodeOf(args));
  }

  // The runner is closed before this returns, because System.exit skips pending finally blocks.
  private static int exitCodeOf(String[] args) {
    try {
      return run(args);
    } catch (Throwable failure) {
      // Nothing may leave main: its stack trace would print text of the engine or the system.
      System.err.println(FAILED_TEXT);
      LoggerFactory.getLogger(HouseMatchApplication.class).error("The house match failed", failure);
      return FAILED;
    }
  }

  private static int run(String[] args) {
    try (RunnerHost host = new RunnerHost(runnerSettings())) {
      var playHouseMatch =
          new PlayHouseMatch(strategies -> new RunnerDecisionPort(host, strategies));
      return new HouseMatchCommand(playHouseMatch, System.out, System.err).run(args);
    }
  }

  private static RunnerSettings runnerSettings() {
    Path errorOutput = pathProperty("houseMatch.logDirectory").resolve("runner-errors.log");
    return new RunnerSettings(
        runnerCommand(pathProperty("botRunner.lib")),
        Path.of(System.getProperty("java.io.tmpdir")),
        RunnerSettings.DEFAULT_START_TIMEOUT,
        ProcessBuilder.Redirect.appendTo(errorOutput.toFile()));
  }

  private static List<String> runnerCommand(Path libraries) {
    return List.of(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "--enable-native-access=ALL-UNNAMED",
        "--sun-misc-unsafe-memory-access=allow",
        "-cp",
        libraries + "/*",
        "io.github.petarnenov.millisecondauction.botrunner.BotRunnerApplication");
  }

  // Absolute, because the runner starts in a directory of its own.
  private static Path pathProperty(String name) {
    return Path.of(Objects.requireNonNull(System.getProperty(name), name)).toAbsolutePath();
  }
}
