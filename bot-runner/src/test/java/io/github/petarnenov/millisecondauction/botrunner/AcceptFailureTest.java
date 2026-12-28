package io.github.petarnenov.millisecondauction.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.ResponseCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** A runner process that runs out of file descriptors, so that accepting fails. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class AcceptFailureTest {

  private static final int OPEN_FILES = 64;
  // More than the process can hold open, fewer than it and the backlog take together.
  private static final int IDLE_CONNECTIONS = 100;
  private static final String FIXED_REPORT = "bot runner: (accept|a call) failed: [\\w.]+Exception";

  private static final StrategyResult NO_BIDS_ANSWER =
      new StrategyResult.Decided(List.of(), StrategyMemory.NONE, 1);

  @TempDir private Path logs;

  private final List<SocketChannel> clients = new ArrayList<>();
  private Path socketDirectory;
  private Process runner;

  @AfterEach
  void stopTheRunner() throws IOException, InterruptedException {
    closeClients();
    if (runner != null) {
      runner.destroyForcibly().waitFor();
    }
    Files.deleteIfExists(socketDirectory.resolve("s"));
    Files.delete(socketDirectory);
  }

  @Test
  void reportsOnlyTheClassOfAFailedAcceptAndServesAgain() throws IOException {
    // A socket path is short by nature, unlike the temporary directory of the tests.
    socketDirectory = Files.createTempDirectory(Path.of("/tmp"), "mab-");
    Path socket = socketDirectory.resolve("s");
    Path errors = logs.resolve("errors");
    runner = startRunner(socket, errors);
    var output = runner.inputReader(StandardCharsets.US_ASCII);
    assertEquals(RunnerHandshake.READY_LINE, output.readLine());
    // Loads the call path while descriptors are free, because a class load needs one.
    assertEquals(NO_BIDS_ANSWER, ask(connect(socket)));

    for (int connection = 0; connection < IDLE_CONNECTIONS; connection++) {
      connect(socket);
    }
    awaitLine(errors, "bot runner: accept failed: ");
    closeClients();
    var answer = ask(connect(socket));

    assertEquals(NO_BIDS_ANSWER, answer);
    var reports = Files.readAllLines(errors).stream().filter(line -> line.startsWith("bot "));
    assertTrue(reports.allMatch(line -> line.matches(FIXED_REPORT)), "a report with other text");
  }

  private static Process startRunner(Path socket, Path errors) throws IOException {
    List<String> command =
        List.of(
            "/bin/sh",
            "-c",
            "ulimit -n " + OPEN_FILES + "; exec \"$@\"",
            "sh",
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "--enable-native-access=ALL-UNNAMED",
            "--sun-misc-unsafe-memory-access=allow",
            "-cp",
            System.getProperty("java.class.path"),
            BotRunnerApplication.class.getName(),
            socket.toString());
    return new ProcessBuilder(command).redirectError(errors.toFile()).start();
  }

  private SocketChannel connect(Path socket) throws IOException {
    SocketChannel client = SocketChannel.open(UnixDomainSocketAddress.of(socket));
    clients.add(client);
    return client;
  }

  private void closeClients() throws IOException {
    for (SocketChannel client : clients) {
      client.close();
    }
    clients.clear();
  }

  private void awaitLine(Path errors, String start) throws IOException {
    while (Files.readAllLines(errors).stream().noneMatch(line -> line.startsWith(start))) {
      assertFalse(Thread.currentThread().isInterrupted(), "no accept failed");
      assertTrue(runner.isAlive(), "the runner ended");
      Thread.onSpinWait();
    }
  }

  private static StrategyResult ask(SocketChannel client) throws IOException {
    var source = new StrategySource("export function decide() { return { bids: [] }; }");
    var input = new StrategyInput(1, 100, 1, List.of(), OptionalLong.empty(), StrategyMemory.NONE);
    var message = new ByteArrayOutputStream();
    RequestCodec.write(
        new DecisionRequest(source, input, StrategyLimits.DEFAULT), new DataOutputStream(message));
    Channels.newOutputStream(client).write(message.toByteArray());
    return ResponseCodec.read(
        new DataInputStream(Channels.newInputStream(client)), StrategyLimits.DEFAULT);
  }
}
