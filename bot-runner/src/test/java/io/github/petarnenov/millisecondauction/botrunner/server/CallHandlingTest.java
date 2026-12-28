package io.github.petarnenov.millisecondauction.botrunner.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.petarnenov.millisecondauction.botrunner.sandbox.StrategySandbox;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.ResponseCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The server with its real call handler and sandbox. */
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class CallHandlingTest {

  private static final String REPORT = "bot runner: a call failed: ";
  private static final String MALFORMED =
      "io.github.petarnenov.millisecondauction.runnerprotocol.message.MalformedMessageException";
  private static final String SECRET = "distinctive-5c1e";
  private static final String IDLE = "return { bids: [] };";
  // A built-in that runs no statement and can be cancelled.
  private static final String ENDLESS_REGEX = "/^(a+)+\\1$/.test('a'.repeat(40) + 'b');";

  @AutoClose private static final StrategySandbox SANDBOX = new StrategySandbox();

  private final ByteArrayOutputStream reports = new ByteArrayOutputStream();
  private PrintStream standardError;

  @BeforeEach
  void captureStandardError() {
    standardError = System.err;
    System.setErr(new PrintStream(reports, true, StandardCharsets.UTF_8));
  }

  @AfterEach
  void restoreStandardError() {
    System.setErr(standardError);
  }

  @ParameterizedTest
  @CsvSource({
    "100001,268435456,1000,65536,16384,4096",
    "100000,268435457,1000,65536,16384,4096",
    "100000,268435456,1001,65536,16384,4096",
    "100000,268435456,1000,65537,16384,4096",
    "100000,268435456,1000,65536,16385,4096",
    "100000,268435456,1000,65536,16384,4097"
  })
  void refusesLimitsAboveTheCeilingAndServesTheNextCall(
      long statements, long bytes, int depth, int source, int bids, int memory) throws IOException {
    var limits = new StrategyLimits(statements, bytes, depth, source, bids, memory);

    assertReportedAndStillServing(client -> send(client, request(IDLE, limits)), MALFORMED);
  }

  @Test
  void reportsOnlyTheClassNameOfABrokenRequest() throws IOException {
    assertReportedAndStillServing(
        client -> {
          var message = new ByteArrayOutputStream();
          var out = new DataOutputStream(message);
          out.writeByte(99);
          out.writeChars(SECRET);
          sendAtOnce(client, message);
          client.shutdownOutput();
        },
        MALFORMED);
  }

  @Test
  void reportsAnInterruptedCallWhenServingIsInterrupted() throws Exception {
    var sandbox = new StrategySandbox();
    try (var runner = new ServingRunner(new RunnerServer(sandbox, new PoolSize(1)))) {
      var client = runner.connect();
      send(client, request(ENDLESS_REGEX, StrategyLimits.DEFAULT));
      var strategy = awaitStrategyInRegex();

      runner.acceptor().interrupt();
      runner.awaitEndOfServe();

      assertEquals(
          List.of(REPORT + InterruptedException.class.getName()), reportedLines().toList());
      assertTrue(strategy.join(Duration.ofMinutes(1)), "the cancelled call did not end");
    }
    sandbox.close();
  }

  private interface Call {
    void sendOn(SocketChannel client) throws IOException;
  }

  private void assertReportedAndStillServing(Call failing, String failureClass) throws IOException {
    try (var runner = new ServingRunner(new RunnerServer(SANDBOX, new PoolSize(1)))) {
      var refused = runner.connect();
      failing.sendOn(refused);
      assertEquals(-1, Channels.newInputStream(refused).read(), "a failed call gets no answer");

      // The pool has one thread, so this answer comes only after the report of the first call.
      var next = runner.connect();
      send(next, request(IDLE, StrategyLimits.DEFAULT));
      var answer =
          ResponseCodec.read(
              new DataInputStream(Channels.newInputStream(next)), StrategyLimits.DEFAULT);

      assertEquals(new StrategyResult.Decided(List.of(), StrategyMemory.NONE, 1), answer);
      assertEquals(List.of(REPORT + failureClass), reportedLines().toList());
    }
  }

  private Stream<String> reportedLines() {
    return reports.toString(StandardCharsets.UTF_8).lines().filter(line -> line.startsWith("bot "));
  }

  private static DecisionRequest request(String body, StrategyLimits limits) {
    var source = new StrategySource("export function decide() { " + body + " }");
    var input = new StrategyInput(1, 100, 1, List.of(), OptionalLong.empty(), StrategyMemory.NONE);
    return new DecisionRequest(source, input, limits);
  }

  private static void send(SocketChannel client, DecisionRequest request) throws IOException {
    var message = new ByteArrayOutputStream();
    RequestCodec.write(request, new DataOutputStream(message));
    sendAtOnce(client, message);
  }

  // One write, because a refused request is closed before a writer of many parts is done.
  private static void sendAtOnce(SocketChannel client, ByteArrayOutputStream message)
      throws IOException {
    Channels.newOutputStream(client).write(message.toByteArray());
  }

  private static Thread awaitStrategyInRegex() {
    while (!Thread.currentThread().isInterrupted()) {
      for (var entry : Thread.getAllStackTraces().entrySet()) {
        if (entry.getKey().getName().matches("strategy-\\d+")
            && Stream.of(entry.getValue())
                .anyMatch(frame -> frame.getClassName().contains(".regex."))) {
          return entry.getKey();
        }
      }
      Thread.onSpinWait();
    }
    return fail("no strategy thread reached the regex built-in");
  }
}
