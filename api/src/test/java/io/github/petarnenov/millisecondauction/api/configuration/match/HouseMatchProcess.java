package io.github.petarnenov.millisecondauction.api.configuration.match;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Starts the house match command with its own temporary and log directory. */
final class HouseMatchProcess implements AutoCloseable {

  private static final Duration TIME_LIMIT = Duration.ofMinutes(2);

  private final Path directory;
  private final Path runtime;
  private final Path logs;
  private Path runnerLibraries =
      Path.of(System.getProperty("botRunner.lib", "../bot-runner/build/install/bot-runner/lib"))
          .toAbsolutePath()
          .normalize();

  /** Both streams as bytes, and the processes the command had started while it ran. */
  record Run(int exitCode, byte[] output, byte[] errors, Set<ProcessHandle> runners) {

    String errorText() {
      return new String(errors, UTF_8);
    }

    List<String> outputLines() {
      return new String(output, UTF_8).lines().toList();
    }
  }

  HouseMatchProcess() {
    try {
      // The runner puts its socket below java.io.tmpdir, and a socket path has to be short.
      directory = Files.createTempDirectory(Path.of("/tmp"), "mah-");
      runtime = Files.createDirectory(directory.resolve("t"));
      logs = Files.createDirectory(directory.resolve("l"));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  HouseMatchProcess withRunnerLibraries(Path libraries) {
    runnerLibraries = libraries;
    return this;
  }

  HouseMatchProcess withoutRunnerLibraries() {
    runnerLibraries = null;
    return this;
  }

  // The streams go to files, so that neither can fill a pipe and block the command.
  Run play(String... arguments) throws IOException, InterruptedException {
    Path output = directory.resolve("out");
    Path errors = directory.resolve("err");
    Process process =
        new ProcessBuilder(commandLine(arguments))
            .directory(directory.toFile())
            .redirectOutput(output.toFile())
            .redirectError(errors.toFile())
            .start();
    Set<ProcessHandle> runners = awaitExit(process);
    return new Run(
        process.exitValue(), Files.readAllBytes(output), Files.readAllBytes(errors), runners);
  }

  String log(String name) throws IOException {
    return Files.readString(logs.resolve(name));
  }

  /** What the command left in its temporary directory. */
  List<Path> runtimeLeftOvers() throws IOException {
    try (Stream<Path> entries = Files.list(runtime)) {
      return entries.toList();
    }
  }

  @Override
  public void close() throws IOException {
    try (Stream<Path> paths = Files.walk(directory)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    }
  }

  private List<String> commandLine(String... arguments) {
    List<String> line = new ArrayList<>();
    line.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    line.add("-cp");
    line.add(System.getProperty("java.class.path"));
    line.add("-Djava.io.tmpdir=" + runtime);
    line.add("-Dlogback.configurationFile=logback-house-match.xml");
    line.add("-DhouseMatch.logDirectory=" + logs);
    if (runnerLibraries != null) {
      line.add("-DbotRunner.lib=" + runnerLibraries);
    }
    line.add(HouseMatchApplication.class.getName());
    line.addAll(List.of(arguments));
    return line;
  }

  private static Set<ProcessHandle> awaitExit(Process process) throws InterruptedException {
    Set<ProcessHandle> started = new HashSet<>();
    long deadline = System.nanoTime() + TIME_LIMIT.toNanos();
    while (!process.waitFor(5, TimeUnit.MILLISECONDS)) {
      process.descendants().forEach(started::add);
      if (System.nanoTime() > deadline) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly().waitFor();
        fail("the house match did not end within " + TIME_LIMIT);
      }
    }
    return started;
  }
}
