package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.io.EOFException;
import java.io.IOException;
import java.net.SocketException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A runner that something else starts, held through the lease it grants over a socket of its own.
 * It lives as long as the connection of the lease does.
 */
final class LeasedRunner implements Runner {

  private static final Logger LOG = LoggerFactory.getLogger(LeasedRunner.class);
  private static final Duration PAUSE_BEFORE_RETRY = Duration.ofMillis(50);
  private static final byte[] READY =
      (RunnerHandshake.READY_LINE + "\n").getBytes(StandardCharsets.US_ASCII);
  private static final int DISCARDED_AT_ONCE = 64;

  // Never blocks, so that its end can be seen without a call.
  private final SocketChannel lease;
  private final RunnerCall calls;
  private final Duration endTimeout;

  private LeasedRunner(SocketChannel lease, RunnerCall calls, Duration endTimeout) {
    this.lease = lease;
    this.calls = calls;
    this.endTimeout = endTimeout;
  }

  static LeasedRunner start(LeasedRunnerSettings settings)
      throws IOException, InterruptedException {
    Deadline deadline = Deadline.after(settings.startTimeout());
    SocketChannel lease = takeLease(settings.leaseSocket(), deadline);
    return new LeasedRunner(lease, new RunnerCall(settings.callsSocket()), settings.startTimeout());
  }

  @Override
  public StrategyResult exchange(DecisionRequest request) throws IOException {
    return calls.exchange(request);
  }

  @Override
  public boolean isAlive() {
    try {
      return lease.read(ByteBuffer.allocate(DISCARDED_AT_ONCE)) >= 0;
    } catch (IOException ended) {
      return false;
    }
  }

  /** Ends the lease and waits until the runner's side of it has ended too. */
  @Override
  public synchronized void close() {
    if (!lease.isOpen()) {
      return;
    }
    try (lease) {
      lease.shutdownOutput();
      awaitEnd(Deadline.after(endTimeout));
    } catch (IOException failure) {
      LOG.warn("The lease of a runner did not end cleanly: {}", failure.getClass().getName());
    }
  }

  // Waits through interrupts, as the exit of a child process is waited for.
  private void awaitEnd(Deadline deadline) throws IOException {
    boolean interrupted = false;
    try {
      while (isAlive()) {
        try {
          await(lease, SelectionKey.OP_READ, deadline);
        } catch (InterruptedException whileWaiting) {
          interrupted = true;
        }
      }
    } finally {
      if (interrupted) {
        Thread.currentThread().interrupt();
      }
    }
  }

  // A runner that is not there yet, or still dying, is asked again until the deadline.
  private static SocketChannel takeLease(Path socket, Deadline deadline)
      throws IOException, InterruptedException {
    while (true) {
      try {
        return requestLease(socket, deadline);
      } catch (SocketException | EOFException notYet) {
        deadline.pause(PAUSE_BEFORE_RETRY, notYet);
      }
    }
  }

  private static SocketChannel requestLease(Path socket, Deadline deadline)
      throws IOException, InterruptedException {
    SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
    boolean granted = false;
    try {
      channel.configureBlocking(false);
      connect(channel, socket, deadline);
      awaitReadyLine(channel, deadline);
      granted = true;
      return channel;
    } finally {
      if (!granted) {
        channel.close();
      }
    }
  }

  private static void connect(SocketChannel channel, Path socket, Deadline deadline)
      throws IOException, InterruptedException {
    if (!channel.connect(UnixDomainSocketAddress.of(socket))) {
      do {
        await(channel, SelectionKey.OP_CONNECT, deadline);
      } while (!channel.finishConnect());
    }
  }

  private static void awaitReadyLine(SocketChannel channel, Deadline deadline)
      throws IOException, InterruptedException {
    ByteBuffer line = ByteBuffer.allocate(READY.length);
    while (line.hasRemaining()) {
      await(channel, SelectionKey.OP_READ, deadline);
      if (channel.read(line) < 0) {
        throw new EOFException("the lease ended before the runner was ready");
      }
      if (!Arrays.equals(line.array(), 0, line.position(), READY, 0, line.position())) {
        throw new IOException("the runner answered something else than that it is ready");
      }
    }
  }

  private static void await(SocketChannel channel, int operation, Deadline deadline)
      throws IOException, InterruptedException {
    try (Selector selector = Selector.open()) {
      channel.register(selector, operation);
      while (selector.select(deadline.millisLeft()) == 0) {
        if (Thread.interrupted()) {
          throw new InterruptedException();
        }
      }
    }
  }

  private record Deadline(long endNanos) {

    static Deadline after(Duration timeout) {
      return new Deadline(System.nanoTime() + timeout.toNanos());
    }

    /** At least 1, because a selector takes 0 as no limit. */
    long millisLeft() throws IOException {
      long nanosLeft = endNanos - System.nanoTime();
      if (nanosLeft <= 0) {
        throw new IOException("the runner did not answer in time");
      }
      return Math.max(1, TimeUnit.NANOSECONDS.toMillis(nanosLeft));
    }

    void pause(Duration pause, IOException reason) throws IOException, InterruptedException {
      if (endNanos - System.nanoTime() <= 0) {
        throw new IOException("the runner was not ready in time", reason);
      }
      Thread.sleep(pause);
    }
  }
}
