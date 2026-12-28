package io.github.petarnenov.millisecondauction.botrunner.server;

import io.github.petarnenov.millisecondauction.botrunner.sandbox.StrategySandbox;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Accepts connections and serves them on a bounded pool. */
public final class RunnerServer {

  // The most macOS allows.
  private static final int LISTEN_BACKLOG = 128;
  private static final int WAITING_CALLS = 256;
  private static final Duration PAUSE_AFTER_FAILED_ACCEPT = Duration.ofMillis(100);

  private final Consumer<SocketChannel> calls;
  private final PoolSize poolSize;

  public RunnerServer(StrategySandbox sandbox, PoolSize poolSize) {
    this(new CallHandler(sandbox)::handle, poolSize);
  }

  RunnerServer(Consumer<SocketChannel> calls, PoolSize poolSize) {
    this.calls = calls;
    this.poolSize = poolSize;
  }

  /** Opens the listener on a new Unix domain socket at the path. */
  public static ServerSocketChannel listen(String socketPath) throws IOException {
    ServerSocketChannel listener = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
    try {
      listener.bind(UnixDomainSocketAddress.of(socketPath), LISTEN_BACKLOG);
      return listener;
    } catch (IOException | RuntimeException failure) {
      listener.close();
      throw failure;
    }
  }

  /** Serves until the listener is closed or the accepting thread is interrupted. */
  public void serve(ServerSocketChannel listener) throws InterruptedException {
    try (ThreadPoolExecutor pool = newPool()) {
      while (listener.isOpen()) {
        acceptInto(pool, listener);
      }
    }
  }

  private void acceptInto(ThreadPoolExecutor pool, ServerSocketChannel listener)
      throws InterruptedException {
    try {
      dispatch(pool, listener.accept());
    } catch (ClosedChannelException closed) {
      // The listener is closed, which ends the loop.
    } catch (IOException failure) {
      System.err.println("bot runner: accept failed: " + failure.getClass().getName());
      Thread.sleep(PAUSE_AFTER_FAILED_ACCEPT);
    }
  }

  private void dispatch(ThreadPoolExecutor pool, SocketChannel connection) throws IOException {
    try {
      pool.execute(() -> calls.accept(connection));
    } catch (RejectedExecutionException interrupted) {
      connection.close();
    }
  }

  private ThreadPoolExecutor newPool() {
    return new ThreadPoolExecutor(
        poolSize.threads(),
        poolSize.threads(),
        0,
        TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(WAITING_CALLS),
        Thread.ofPlatform().name("runner-call-", 0).factory(),
        RunnerServer::waitForRoom);
  }

  // With a full queue the accepting thread waits, so further connections wait in the system.
  private static void waitForRoom(Runnable call, ThreadPoolExecutor pool) {
    try {
      pool.getQueue().put(call);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new RejectedExecutionException(interrupted);
    }
  }
}
