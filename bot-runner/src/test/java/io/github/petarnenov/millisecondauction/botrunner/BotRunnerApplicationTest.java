package io.github.petarnenov.millisecondauction.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.SocketException;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The start failures of the process and its life under a lease; what calls answer is tested through
 * the API.
 */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class BotRunnerApplicationTest {

  private static final int START_FAILED = 1;
  private static final int WRONG_USAGE = 2;
  private static final int LEASE_ENDED = 3;
  private static final long DEADLINE_SECONDS = 60;
  private static final String USAGE = "usage: bot-runner <calls socket path> [<lease socket path>]";
  private static final String CLASS_PATH = System.getProperty("java.class.path");

  @TempDir private Path directory;

  @ParameterizedTest
  @ValueSource(ints = {0, 3})
  void refusesAnythingButOneOrTwoArguments(int arguments) throws Exception {
    var run = run(List.of(), List.of("a", "b", "c").subList(0, arguments));

    assertEquals(WRONG_USAGE, run.exitCode());
    assertEquals(USAGE, run.lastErrorLine());
  }

  @Test
  void saysReadyOnlyOverTheLeaseAndEndsWithIt() throws Exception {
    try (var runner = RunnerUnderTest.start(directory)) {
      try (var lease = runner.takeLease()) {
        assertEquals(RunnerHandshake.READY_LINE + "\n", runner.readReadyLine(lease));
      }

      assertEquals(LEASE_ENDED, runner.awaitExit());
      assertEquals("", runner.output());
    }
  }

  @Test
  void endsWithItsLeaseWhileACallIsInProgress() throws Exception {
    try (var runner = RunnerUnderTest.start(directory);
        var lease = runner.takeLease()) {
      runner.readReadyLine(lease);
      try (var call = runner.call(uncancellableRequest())) {
        runner.awaitThreadDump("runner-call-0", "StrategySandbox");

        lease.shutdownOutput();

        assertEquals(LEASE_ENDED, runner.awaitExit());
        assertEquals(-1, readOrEnd(call), "the unfinished call was answered");
      }
    }
  }

  // The control of the next test: watching the parent takes a thread of the JDK with this name.
  @Test
  void watchesItsParentWithoutALease() throws Exception {
    try (var runner = RunnerUnderTest.startWithoutLease(directory)) {
      runner.awaitOutput(RunnerHandshake.READY_LINE);

      assertTrue(runner.threadDump().contains("process reaper"));
    }
  }

  @Test
  void watchesNoParentUnderALease() throws Exception {
    try (var runner = RunnerUnderTest.start(directory);
        var lease = runner.takeLease()) {
      runner.readReadyLine(lease);

      assertFalse(runner.threadDump().contains("process reaper"));
    }
  }

  @Test
  void namesOnlyTheClassOfAFailureToOpenTheLease() throws Exception {
    Path unusable = directory.resolve("missing").resolve("l");

    try (var runner = RunnerUnderTest.start(directory, unusable)) {
      assertEquals(START_FAILED, runner.awaitExit());
      assertTrue(
          runner.errors().matches("(?s).*bot runner: cannot listen: [\\w.]+Exception\\R"),
          runner.errors());
    }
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

  private static DecisionRequest uncancellableRequest() {
    // A built-in that runs no statement and cannot be cancelled.
    var source =
        new StrategySource(
            "export function decide() {"
                + " Array.prototype.indexOf.call({ length: 2 ** 53 - 1 }, 1);"
                + " return { bids: [] }; }");
    var input = new StrategyInput(1, 100, 1, List.of(), OptionalLong.empty(), StrategyMemory.NONE);
    return new DecisionRequest(source, input, StrategyLimits.DEFAULT);
  }

  private static int readOrEnd(SocketChannel call) {
    try {
      return call.read(ByteBuffer.allocate(1));
    } catch (IOException reset) {
      return -1;
    }
  }

  /** A real runner process with a socket for calls and, unless it is a child, one for a lease. */
  private static final class RunnerUnderTest implements AutoCloseable {

    private final Path sockets;
    private final Optional<Path> leaseSocket;
    private final Path output;
    private final Path errors;
    private final Process process;

    private RunnerUnderTest(Path files, Path sockets, Optional<Path> leaseSocket)
        throws IOException {
      this.sockets = sockets;
      this.leaseSocket = leaseSocket;
      this.output = files.resolve("output");
      this.errors = files.resolve("errors");
      List<String> command =
          new ArrayList<>(
              List.of(
                  Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                  "-cp",
                  CLASS_PATH,
                  BotRunnerApplication.class.getName(),
                  sockets.resolve("c").toString()));
      leaseSocket.map(Path::toString).ifPresent(command::add);
      this.process =
          new ProcessBuilder(command)
              .redirectOutput(output.toFile())
              .redirectError(errors.toFile())
              .start();
    }

    static RunnerUnderTest start(Path files) throws IOException {
      Path sockets = shortDirectory();
      return new RunnerUnderTest(files, sockets, Optional.of(sockets.resolve("l")));
    }

    static RunnerUnderTest startWithoutLease(Path files) throws IOException {
      return new RunnerUnderTest(files, shortDirectory(), Optional.empty());
    }

    static RunnerUnderTest start(Path files, Path leaseSocket) throws IOException {
      return new RunnerUnderTest(files, shortDirectory(), Optional.of(leaseSocket));
    }

    // A socket path is short by nature, unlike the temporary directory of the tests.
    private static Path shortDirectory() throws IOException {
      return Files.createTempDirectory(Path.of("/tmp"), "mab-");
    }

    // The socket is not there, or not listening, until the runner is ready.
    SocketChannel takeLease() throws IOException {
      var address = UnixDomainSocketAddress.of(leaseSocket.orElseThrow());
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(DEADLINE_SECONDS);
      while (true) {
        try {
          return SocketChannel.open(address);
        } catch (SocketException notYet) {
          assertTrue(process.isAlive() && System.nanoTime() < deadline, "no lease to take");
          Thread.onSpinWait();
        }
      }
    }

    String readReadyLine(SocketChannel lease) throws IOException {
      var line = ByteBuffer.allocate(RunnerHandshake.READY_LINE.length() + 1);
      while (line.hasRemaining() && lease.read(line) >= 0) {
        // Until the line is complete.
      }
      return new String(line.array(), 0, line.position(), StandardCharsets.US_ASCII);
    }

    SocketChannel call(DecisionRequest request) throws IOException {
      var call = SocketChannel.open(UnixDomainSocketAddress.of(sockets.resolve("c")));
      var out = new DataOutputStream(Channels.newOutputStream(call));
      RequestCodec.write(request, out);
      out.flush();
      return call;
    }

    String threadDump() throws IOException, InterruptedException {
      var jcmd =
          new ProcessBuilder(
                  Path.of(System.getProperty("java.home"), "bin", "jcmd").toString(),
                  Long.toString(process.pid()),
                  "Thread.print")
              .redirectErrorStream(true)
              .start();
      var dump = new String(jcmd.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      assertEquals(0, jcmd.waitFor(), dump);
      return dump;
    }

    /** Waits until one thread of the runner has the name and a frame with the text. */
    void awaitThreadDump(String thread, String frame) throws IOException, InterruptedException {
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(DEADLINE_SECONDS);
      while (Stream.of(threadDump().split("\\R\\R"))
          .noneMatch(stack -> stack.contains(thread) && stack.contains(frame))) {
        assertTrue(System.nanoTime() < deadline, "the call did not reach the sandbox");
      }
    }

    void awaitOutput(String line) throws IOException {
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(DEADLINE_SECONDS);
      while (!output().contains(line)) {
        assertTrue(process.isAlive() && System.nanoTime() < deadline, "no output");
        Thread.onSpinWait();
      }
    }

    int awaitExit() throws InterruptedException {
      assertTrue(process.waitFor(DEADLINE_SECONDS, TimeUnit.SECONDS), "the runner did not end");
      return process.exitValue();
    }

    String output() throws IOException {
      return Files.readString(output);
    }

    String errors() throws IOException {
      return Files.readString(errors);
    }

    @Override
    public void close() throws IOException {
      process.destroyForcibly().onExit().join();
      Files.deleteIfExists(sockets.resolve("c"));
      Files.deleteIfExists(sockets.resolve("l"));
      Files.delete(sockets);
    }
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
