package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** Where the error output of a runner goes. */
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class RunnerErrorOutputTest {

  private static final List<String> COMMAND = List.of("/bin/sh", "-c", "echo raw-runner-text >&2");

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @TempDir private Path files;

  @Test
  void reachesTheConfiguredFile() throws IOException {
    Path errors = files.resolve("errors.log");
    var settings =
        new RunnerSettings(
            COMMAND,
            workspace.directory(),
            Duration.ofMinutes(1),
            Redirect.appendTo(errors.toFile()));
    try (var host = new RunnerHost(settings)) {
      var port = new RunnerDecisionPort(host, bots(new StrategySource("any")));

      assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));
    }

    assertEquals(List.of("raw-runner-text"), Files.readAllLines(errors));
  }

  @Test
  void refusesSettingsThatSayNothingAboutIt() {
    assertThrows(
        NullPointerException.class,
        () -> new RunnerSettings(COMMAND, files, Duration.ofSeconds(1), null));
  }

  @Test
  void isInheritedUnlessSaidOtherwise() {
    var withTimeout = new RunnerSettings(COMMAND, files, Duration.ofSeconds(1));
    var withDefaults = new RunnerSettings(COMMAND, files);

    assertEquals(Redirect.INHERIT, withTimeout.errorOutput());
    assertEquals(Redirect.INHERIT, withDefaults.errorOutput());
  }
}
