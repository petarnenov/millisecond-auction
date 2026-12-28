package io.github.petarnenov.millisecondauction.botrunner;

import io.github.petarnenov.millisecondauction.botrunner.sandbox.StrategySandbox;
import io.github.petarnenov.millisecondauction.botrunner.server.PoolSize;
import io.github.petarnenov.millisecondauction.botrunner.server.RunnerServer;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import java.io.IOException;
import java.nio.channels.ServerSocketChannel;

/** The bot runner process. Its one argument is the path of the socket it listens on. */
public final class BotRunnerApplication {

  private static final int START_FAILED = 1;
  private static final int WRONG_USAGE = 2;

  private BotRunnerApplication() {}

  public static void main(String[] args) {
    if (args.length != 1) {
      System.err.println("usage: bot-runner <socket path>");
      System.exit(WRONG_USAGE);
    }
    endWithParent();
    try {
      start(args[0]);
    } catch (IOException | IllegalArgumentException failure) {
      fail("cannot listen: " + failure.getClass().getName());
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    } catch (Throwable failure) {
      // Nothing may leave main: its stack trace would print text of the engine or the system.
      fail("failed: " + failure.getClass().getName());
    }
  }

  private static void start(String socketPath) throws IOException, InterruptedException {
    Runtime runtime = Runtime.getRuntime();
    PoolSize poolSize;
    try {
      poolSize = PoolSize.of(runtime.availableProcessors(), runtime.maxMemory());
    } catch (IllegalStateException heapTooSmall) {
      fail(heapTooSmall.getMessage());
      return;
    }
    serve(socketPath, poolSize);
  }

  private static void serve(String socketPath, PoolSize poolSize)
      throws IOException, InterruptedException {
    try (StrategySandbox sandbox = new StrategySandbox();
        ServerSocketChannel listener = RunnerServer.listen(socketPath)) {
      System.out.println(RunnerHandshake.READY_LINE);
      System.out.flush();
      new RunnerServer(sandbox, poolSize).serve(listener);
    }
  }

  private static void fail(String fixedText) {
    System.err.println("bot runner: " + fixedText);
    System.exit(START_FAILED);
  }

  // The runner must not outlive the process that started it; in a container there is none.
  private static void endWithParent() {
    ProcessHandle.current()
        .parent()
        .ifPresent(parent -> parent.onExit().thenRun(() -> Runtime.getRuntime().halt(0)));
  }
}
