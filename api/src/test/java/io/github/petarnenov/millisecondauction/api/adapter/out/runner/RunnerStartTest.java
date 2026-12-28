package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Runners that do not get ready, told with small commands of the system. */
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class RunnerStartTest {

  private static final String VOIDED = "The match is void: a decision of a round is unknown";
  private static final long DEADLINE_SECONDS = 30;

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @TempDir private Path files;

  // The socket path is appended to each command, where the shell does not read it.
  static Stream<Arguments> commandsThatNeverGetReady() {
    var generous = Duration.ofMinutes(1);
    return Stream.of(
        Arguments.of("missing executable", List.of("/nonexistent/java"), generous),
        Arguments.of("prints something else", shell("echo HELLO"), generous),
        Arguments.of("ends before it is ready", shell("exit 0"), generous),
        Arguments.of("never ready", shell("exec /bin/sleep 120"), Duration.ofSeconds(1)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("commandsThatNeverGetReady")
  void voidsTheMatchAndLeavesNothingBehind(String name, List<String> command, Duration timeout)
      throws IOException {
    var port = port(command, timeout);

    var voided =
        assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));

    assertEquals(VOIDED, voided.getMessage());
    assertNothingLeft();
  }

  @Test
  void voidsWithinTheStartTimeoutWhenAGrandchildKeepsTheOutputOpen()
      throws IOException, InterruptedException {
    Path grandchild = files.resolve("grandchild");
    var command =
        List.of("/bin/sh", "-c", "/bin/sleep 120 & echo $! > \"$0\"; wait", grandchild.toString());
    var port = port(command, Duration.ofSeconds(3));
    var call = new FutureTask<>(() -> port.decide(List.of(Matches.view())));
    var caller = Thread.ofPlatform().start(call);
    try {
      var failure =
          assertThrows(
              ExecutionException.class, () -> call.get(DEADLINE_SECONDS, TimeUnit.SECONDS));

      assertEquals(VOIDED, failure.getCause().getMessage());
      assertNothingLeft();
    } finally {
      // Its end closes the output, which frees a start that still waits for it.
      end(grandchild);
      caller.join();
    }
  }

  @Test
  void voidsWhenTheRuntimeDirectoryIsMissing() {
    var settings =
        new RunnerSettings(List.of("/usr/bin/true"), files.resolve("missing").resolve("below"));
    try (var host = new RunnerHost(settings)) {
      var port = new RunnerDecisionPort(host, bots(new StrategySource("any")));

      assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));
    }
  }

  // Deleting fails in the first case, walking the directory in the second.
  @ParameterizedTest
  @ValueSource(
      strings = {
        ": > \"$d/x\"; /bin/chmod 500 \"$d\"",
        "/bin/mkdir \"$d/x\"; /bin/chmod 000 \"$d/x\""
      })
  void stillVoidsWhenTheDirectoryOfTheRunnerCannotBeRemoved(String obstruction) throws IOException {
    var port = port(shell("d=${1%/*}; " + obstruction, "sh"), Duration.ofMinutes(1));
    try {
      var voided =
          assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));

      assertEquals(VOIDED, voided.getMessage());
      assertEquals(1, workspace.leftOvers().size());
    } finally {
      for (Path left : workspace.leftOvers()) {
        makeAccessible(left);
        makeAccessible(left.resolve("x"));
      }
    }
  }

  @Test
  void startsTheRunnerWithAnEmptyEnvironment() throws IOException {
    Path dump = files.resolve("environment");
    var command =
        List.of(
            "/usr/bin/awk",
            "-v",
            "out=" + dump,
            "BEGIN { for (name in ENVIRON) print name > out; print \"END\" > out }");
    var port = port(command, Duration.ofMinutes(1));

    assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));

    assertFalse(System.getenv().isEmpty(), "the parent has no variables to withhold");
    assertEquals(List.of("END"), Files.readAllLines(dump));
  }

  private RunnerDecisionPort port(List<String> command, Duration startTimeout) {
    return new RunnerDecisionPort(
        workspace.host(command, startTimeout), bots(new StrategySource("any")));
  }

  private void assertNothingLeft() throws IOException {
    assertEquals(0, ProcessHandle.current().children().filter(ProcessHandle::isAlive).count());
    assertEquals(List.of(), workspace.leftOvers());
  }

  private static void makeAccessible(Path path) throws IOException {
    Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwx------"));
  }

  private static List<String> shell(String script, String... arguments) {
    return Stream.concat(Stream.of("/bin/sh", "-c", script), Stream.of(arguments)).toList();
  }

  private static void end(Path processNumber) throws IOException {
    if (Files.exists(processNumber)) {
      long pid = Long.parseLong(Files.readString(processNumber).strip());
      ProcessHandle.of(pid).ifPresent(ProcessHandle::destroyForcibly);
    }
  }
}
