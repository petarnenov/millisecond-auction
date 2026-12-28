package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.strategy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.StandardProtocolFamily;
import java.nio.channels.ServerSocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Hostile strategies in a real runner process with the production limits. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class RunnerProcessHostileTest {

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @TempDir private Path targets;

  @ParameterizedTest
  @CsvSource({
    "hostile/environment,5",
    "hostile/socket,5",
    "hostile/file-read,6",
    "hostile/file-write,4",
    "hostile/thread,4",
    "hostile/process,6"
  })
  void reachesNothingOfTheHost(String name, int attempts) throws IOException, InterruptedException {
    Path marker = targets.resolve("marker");
    Path secret = secretModule();
    var runner = workspace.botRunnerHost().process();
    try (var listener = ServerSocketChannel.open(StandardProtocolFamily.INET)) {
      listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
      listener.configureBlocking(false);
      var source = aimed(strategy(name), marker, secret, listener);

      var result = runner.exchange(request(source));

      var decided = assertInstanceOf(StrategyResult.Decided.class, result);
      assertEquals(allDenied(attempts), decided.memory());
      assertNull(listener.accept(), "a connection was opened");
    }
    assertFalse(Files.exists(marker), "a file was written");
    assertEquals(
        List.of(),
        ProcessHandle.current().children().flatMap(ProcessHandle::children).toList(),
        "the runner has a child process");
    var next = runner.exchange(request(strategy("match/invalid-output")));
    assertEquals(new StrategyResult.Failed(StrategyFailure.INVALID_OUTPUT, 1), next);
  }

  @Test
  void refusesAStaticImportOfAFileOfTheHost() throws IOException, InterruptedException {
    String code = strategy("hostile/file-read-static-import").code();
    var source = new StrategySource(code.replace("__SECRET__", secretModule().toString()));
    var runner = workspace.botRunnerHost().process();

    var result = runner.exchange(request(source));

    assertEquals(new StrategyResult.Failed(StrategyFailure.EXCEPTION, 0), result);
  }

  // A valid module by name and content, so that only the denied file access can refuse it.
  private Path secretModule() throws IOException {
    return Files.writeString(targets.resolve("secret.mjs"), "export const secret = 1;");
  }

  private static StrategySource aimed(
      StrategySource source, Path marker, Path secret, ServerSocketChannel listener)
      throws IOException {
    int port = ((InetSocketAddress) listener.getLocalAddress()).getPort();
    return new StrategySource(
        source
            .code()
            .replace("__MARKER__", marker.toString())
            .replace("__SECRET__", secret.toString())
            .replace("__PORT__", Integer.toString(port)));
  }

  private static StrategyMemory allDenied(int attempts) {
    return new StrategyMemory(
        Collections.nCopies(attempts, "\"denied\"").stream()
            .collect(Collectors.joining(",", "[", "]")));
  }

  private static DecisionRequest request(StrategySource source) {
    var input = new StrategyInput(1, 100, 1, List.of(), OptionalLong.empty(), StrategyMemory.NONE);
    return new DecisionRequest(source, input, StrategyLimits.DEFAULT);
  }
}
