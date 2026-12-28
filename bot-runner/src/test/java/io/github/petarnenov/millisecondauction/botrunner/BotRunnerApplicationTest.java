package io.github.petarnenov.millisecondauction.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The start failures of the process; what a started runner does is tested through the API. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class BotRunnerApplicationTest {

  private static final int START_FAILED = 1;
  private static final int WRONG_USAGE = 2;
  private static final String CLASS_PATH = System.getProperty("java.class.path");

  @TempDir private Path directory;

  @ParameterizedTest
  @ValueSource(ints = {0, 2})
  void refusesAnythingButOneArgument(int arguments) throws Exception {
    var run = run(List.of(), List.of("a", "b").subList(0, arguments));

    assertEquals(WRONG_USAGE, run.exitCode());
    assertEquals("usage: bot-runner <socket path>", run.lastErrorLine());
  }

  @Test
  void namesOnlyTheClassOfAFailureToListen() throws Exception {
    Path unusable = directory.resolve("missing").resolve("s");

    var run = run(List.of(), List.of(unusable.toString()));

    assertEquals(START_FAILED, run.exitCode());
    assertTrue(
        run.lastErrorLine().matches("bot runner: cannot listen: [\\w.]+Exception"),
        run.lastErrorLine());
  }

  @Test
  void refusesAHeapTooSmallForOneCall() throws Exception {
    var run = run(List.of("-Xmx256m"), List.of(directory.resolve("s").toString()));

    assertEquals(START_FAILED, run.exitCode());
    assertEquals("bot runner: the bot runner needs at least 512 MB of heap", run.lastErrorLine());
  }

  @Test
  void namesOnlyTheClassOfAFailureThatIsNotAboutListening() throws Exception {
    String withoutTheScriptEngine =
        Stream.of(CLASS_PATH.split(File.pathSeparator))
            .filter(entry -> !entry.contains("graalvm"))
            .collect(Collectors.joining(File.pathSeparator));

    var run =
        run(List.of("-cp", withoutTheScriptEngine), List.of(directory.resolve("s").toString()));

    assertEquals(START_FAILED, run.exitCode());
    assertEquals("bot runner: failed: java.lang.NoClassDefFoundError", run.lastErrorLine());
    assertTrue(run.errors().stream().noneMatch(line -> line.startsWith("\tat ")), "a stack trace");
  }

  private record Run(int exitCode, List<String> errors) {
    String lastErrorLine() {
      return errors.isEmpty() ? "" : errors.getLast();
    }
  }

  // The flags follow the class path of the tests, so that a class path among them replaces it.
  private Run run(List<String> flags, List<String> arguments)
      throws IOException, InterruptedException {
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    command.add("-cp");
    command.add(CLASS_PATH);
    command.addAll(flags);
    command.add(BotRunnerApplication.class.getName());
    command.addAll(arguments);
    File errors = directory.resolve("errors").toFile();
    var process = new ProcessBuilder(command).redirectError(errors).start();
    try {
      assertTrue(process.waitFor(2, TimeUnit.MINUTES), "the runner did not end");
      var lines = Files.readAllLines(errors.toPath(), StandardCharsets.UTF_8);
      return new Run(process.exitValue(), lines);
    } finally {
      process.destroyForcibly();
    }
  }
}
