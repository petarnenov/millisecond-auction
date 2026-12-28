package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.strategy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class RunnerDecisionPortTest {

  private static final long ABOVE_EXACT = 1L << 53;

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @TempDir private Path files;

  static Stream<BotView> viewsWithAnAmountThatScriptCannotHold() {
    return Stream.of(
        Matches.view(ABOVE_EXACT, 50, OptionalLong.empty()),
        Matches.view(100, ABOVE_EXACT, OptionalLong.empty()),
        Matches.view(100, 50, OptionalLong.of(ABOVE_EXACT)));
  }

  @ParameterizedTest
  @MethodSource("viewsWithAnAmountThatScriptCannotHold")
  void voidsBeforeAnythingIsStarted(BotView view) {
    Path started = files.resolve("started");
    var host = workspace.host(List.of("/usr/bin/touch", started.toString()), Duration.ofMinutes(1));
    var port = new RunnerDecisionPort(host, bots(new StrategySource("any")));

    assertThrows(MatchVoidedException.class, () -> port.decide(List.of(view)));

    assertFalse(Files.exists(started), "a runner was started");
  }

  @Test
  void voidsAnInterruptedMatchWhileTheRunnerStarts() throws IOException {
    var port = counter(workspace.botRunnerHost());

    assertVoidedAndStillInterrupted(port);

    assertEquals(0, ProcessHandle.current().children().filter(ProcessHandle::isAlive).count());
    assertEquals(List.of(), workspace.leftOvers());
  }

  @Test
  void voidsAnInterruptedMatchAndEndsItsRunner() throws IOException {
    var port = counter(workspace.botRunnerHost());
    port.decide(List.of(Matches.view()));

    assertVoidedAndStillInterrupted(port);

    assertEquals(0, ProcessHandle.current().children().filter(ProcessHandle::isAlive).count());
    assertEquals(List.of(), workspace.leftOvers());
  }

  @Test
  void refusesABotWithoutAStrategy() {
    var port = new RunnerDecisionPort(workspace.botRunnerHost(), Map.of());

    assertThrows(NullPointerException.class, () -> port.decide(List.of(Matches.view())));
  }

  @Test
  void asksNoRunnerWhenNoBotHasToDecide() {
    var port = counter(workspace.host(List.of("/nonexistent/java"), Duration.ofMinutes(1)));

    assertEquals(Map.of(), port.decide(List.of()));
  }

  @Test
  void refusesSettingsWithoutACommand() {
    assertThrows(IllegalArgumentException.class, () -> new RunnerSettings(List.of(), files));
  }

  @ParameterizedTest
  @ValueSource(longs = {0, -1})
  void refusesAStartTimeoutThatIsNotPositive(long seconds) {
    var timeout = Duration.ofSeconds(seconds);

    assertThrows(
        IllegalArgumentException.class, () -> new RunnerSettings(List.of("java"), files, timeout));
  }

  private static RunnerDecisionPort counter(RunnerHost host) {
    return new RunnerDecisionPort(host, bots(strategy("match/counter")));
  }

  private static void assertVoidedAndStillInterrupted(RunnerDecisionPort port) {
    Thread.currentThread().interrupt();
    try {
      assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));
      assertTrue(Thread.currentThread().isInterrupted(), "the interrupt was lost");
    } finally {
      Thread.interrupted();
    }
  }
}
