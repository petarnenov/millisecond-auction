package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The runtime directory of one test and the hosts that use it. */
public final class RunnerWorkspace implements AutoCloseable {

  public static final String JAVA =
      Path.of(System.getProperty("java.home"), "bin", "java").toString();

  // Relative to the api project, in which Gradle runs the tests, unless the build names it.
  private static final Path RUNNER_LIBRARIES =
      Path.of(System.getProperty("botRunner.lib", "../bot-runner/build/install/bot-runner/lib"))
          .toAbsolutePath()
          .normalize();

  private final Path directory;
  private final List<RunnerHost> hosts = new ArrayList<>();

  public RunnerWorkspace() {
    try {
      // A socket path is short by nature, unlike the temporary directory of the tests.
      directory = Files.createTempDirectory(Path.of("/tmp"), "mab-");
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /** The documented command of the installed bot runner. */
  public static List<String> botRunnerCommand() {
    if (!Files.isDirectory(RUNNER_LIBRARIES)) {
      throw new IllegalStateException("run :bot-runner:installDist before the api tests");
    }
    return List.of(
        JAVA,
        "--enable-native-access=ALL-UNNAMED",
        "--sun-misc-unsafe-memory-access=allow",
        "-cp",
        RUNNER_LIBRARIES + "/*",
        "io.github.petarnenov.millisecondauction.botrunner.BotRunnerApplication");
  }

  public static StrategySource strategy(String name) {
    String resource = "/strategies/" + name + ".js";
    try (InputStream source = RunnerWorkspace.class.getResourceAsStream(resource)) {
      return new StrategySource(new String(source.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /** The strategies of the bots 1, 2 and so on, in this order. */
  public static Map<BotId, StrategySource> bots(StrategySource... sources) {
    Map<BotId, StrategySource> bots = new LinkedHashMap<>();
    for (StrategySource source : sources) {
      bots.put(new BotId(bots.size() + 1), source);
    }
    return bots;
  }

  public RunnerHost botRunnerHost() {
    return host(botRunnerCommand(), Duration.ofMinutes(1));
  }

  public RunnerHost host(List<String> command, Duration startTimeout) {
    var host = new RunnerHost(new RunnerSettings(command, directory, startTimeout));
    hosts.add(host);
    return host;
  }

  Path directory() {
    return directory;
  }

  /** What the hosts left in the runtime directory. */
  List<Path> leftOvers() throws IOException {
    try (Stream<Path> entries = Files.list(directory)) {
      return entries.toList();
    }
  }

  @Override
  public void close() throws IOException {
    hosts.forEach(RunnerHost::close);
    try (Stream<Path> paths = Files.walk(directory)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    }
  }
}
