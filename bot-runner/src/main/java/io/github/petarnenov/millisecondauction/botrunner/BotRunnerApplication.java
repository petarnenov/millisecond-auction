package io.github.petarnenov.millisecondauction.botrunner;

import io.github.petarnenov.millisecondauction.botrunner.sandbox.StrategySandbox;
import io.github.petarnenov.millisecondauction.botrunner.server.Lease;
import io.github.petarnenov.millisecondauction.botrunner.server.PoolSize;
import io.github.petarnenov.millisecondauction.botrunner.server.RunnerServer;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import java.io.IOException;
import java.nio.channels.ServerSocketChannel;
import java.util.Optional;

/**
 * The bot runner process. Its first argument is the path of the socket it listens on for calls.
 * With the path of a lease socket as a second argument it lives as long as its lease, otherwise as
 * long as its parent process.
 */
public final class BotRunnerApplication {

  private static final int START_FAILED = 1;
  private static final int WRONG_USAGE = 2;
  private static final int LEASE_ENDED = 3;

  private BotRunnerApplication() {}

  public static void main(String[] args) {
    if (args.length < 1 || args.length > 2) {
      System.err.println("usage: bot-runner <calls socket path> [<lease socket path>]");
      System.exit(WRONG_USAGE);
    }
    Optional<String> leasePath = args.length == 2 ? Optional.of(args[1]) : Optional.empty();
    if (leasePath.isEmpty()) {
      endWithParent();
    }
    try {
      start(args[0], leasePath);
    } catch (IOException | IllegalArgumentException failure) {
      fail("cannot listen: " + failure.getClass().getName());
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    } catch (Throwable failure) {
      // Nothing may leave main: its stack trace would print text of the engine or the system.
      fail("failed: " + failure.getClass().getName());
    }
  }

  private static void start(String callsPath, Optional<String> leasePath)
      throws IOException, InterruptedException {
    Runtime runtime = Runtime.getRuntime();
    PoolSize poolSize;
    try {
      poolSize = PoolSize.of(runtime.availableProcessors(), runtime.maxMemory());
    } catch (IllegalStateException heapTooSmall) {
      fail(heapTooSmall.getMessage());
      return;
    }
    serve(callsPath, leasePath, poolSize);
  }

  private static void serve(String callsPath, Optional<String> leasePath, PoolSize poolSize)
      throws IOException, InterruptedException {
    try (StrategySandbox sandbox = new StrategySandbox();
        ServerSocketChannel listener = RunnerServer.listen(callsPath)) {
      announceReady(leasePath);
      new RunnerServer(sandbox, poolSize).serve(listener);
    }
  }

  private static void announceReady(Optional<String> leasePath) throws IOException {
    if (leasePath.isPresent()) {
      Lease.grantOnce(leasePath.get(), () -> Runtime.getRuntime().halt(LEASE_ENDED));
    } else {
      System.out.println(RunnerHandshake.READY_LINE);
      System.out.flush();
    }
  }

  private static void fail(String fixedText) {
    System.err.println("bot runner: " + fixedText);
    System.exit(START_FAILED);
  }

  // The runner must not outlive the process that started it.
  private static void endWithParent() {
    ProcessHandle.current()
        .parent()
        .ifPresent(parent -> parent.onExit().thenRun(() -> Runtime.getRuntime().halt(0)));
  }
}
