package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.ResponseCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One runner child process with an empty environment and a private directory for its socket. */
final class RunnerProcess implements AutoCloseable {

  private static final Logger LOG = LoggerFactory.getLogger(RunnerProcess.class);

  private final Process process;
  private final Path directory;
  private final Path socket;

  private RunnerProcess(Process process, Path directory, Path socket) {
    this.process = process;
    this.directory = directory;
    this.socket = socket;
  }

  /** Returns a runner that is ready, or leaves neither a process nor a directory behind. */
  static RunnerProcess start(RunnerSettings settings) throws IOException, InterruptedException {
    Path directory = createPrivateDirectory(settings.runtimeDirectory());
    RunnerProcess runner = null;
    boolean ready = false;
    try {
      runner = launch(settings.command(), directory);
      runner.awaitReady(settings.startTimeout());
      ready = true;
      return runner;
    } finally {
      if (!ready) {
        discard(runner, directory);
      }
    }
  }

  StrategyResult exchange(DecisionRequest request) throws IOException {
    try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(socket));
        DataOutputStream out =
            new DataOutputStream(new BufferedOutputStream(Channels.newOutputStream(channel)));
        DataInputStream in =
            new DataInputStream(new BufferedInputStream(Channels.newInputStream(channel)))) {
      RequestCodec.write(request, out);
      out.flush();
      return ResponseCodec.read(in, request.limits());
    }
  }

  boolean isAlive() {
    return process.isAlive();
  }

  /** Kills the process, waits for its exit and removes its directory; safe to repeat. */
  @Override
  public synchronized void close() {
    process.destroyForcibly().onExit().join();
    remove(directory);
  }

  private static Path createPrivateDirectory(Path parent) throws IOException {
    var ownerOnly = PosixFilePermissions.fromString("rwx------");
    return Files.createTempDirectory(
        parent.toAbsolutePath(), "r", PosixFilePermissions.asFileAttribute(ownerOnly));
  }

  private static RunnerProcess launch(List<String> command, Path directory) throws IOException {
    Path socket = directory.resolve("s");
    List<String> commandLine = new ArrayList<>(command);
    commandLine.add(socket.toString());
    ProcessBuilder builder =
        new ProcessBuilder(commandLine)
            .directory(directory.toFile())
            .redirectError(ProcessBuilder.Redirect.INHERIT);
    builder.environment().clear();
    return new RunnerProcess(builder.start(), directory, socket);
  }

  // The read runs on its own thread, because a read from a process cannot be timed out.
  private void awaitReady(Duration timeout) throws IOException, InterruptedException {
    FutureTask<Boolean> ready = new FutureTask<>(() -> printsReadyLine(process.getInputStream()));
    Thread.ofVirtual().name("runner-ready").start(ready);
    try {
      if (!ready.get(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
        throw new IOException("the runner ended or printed something else before it was ready");
      }
    } catch (TimeoutException late) {
      throw new IOException("the runner was not ready in time", late);
    } catch (ExecutionException failed) {
      throw new IOException("the output of the runner cannot be read", failed);
    }
  }

  private static boolean printsReadyLine(InputStream output) throws IOException {
    byte[] expected = (RunnerHandshake.READY_LINE + "\n").getBytes(StandardCharsets.US_ASCII);
    return Arrays.equals(expected, output.readNBytes(expected.length));
  }

  private static void discard(RunnerProcess runner, Path directory) {
    if (runner == null) {
      remove(directory);
    } else {
      runner.close();
    }
  }

  private static void remove(Path directory) {
    if (Files.notExists(directory)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(directory)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    } catch (IOException | UncheckedIOException failure) {
      LOG.warn("A runner directory was not removed: {}", failure.getClass().getName());
    }
  }
}
