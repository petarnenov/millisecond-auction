package io.github.petarnenov.millisecondauction.botrunner.server;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;

/**
 * The one lease of a runner, over a socket of its own. Who holds it learns that the runner accepts
 * calls, and its end tells the runner that nobody needs it any more.
 */
public final class Lease {

  private static final int DISCARDED_AT_ONCE = 64;

  private Lease() {}

  /**
   * Opens the socket and grants the lease to the first connection, on a thread of its own. The
   * action runs once the lease has ended, or cannot be granted.
   */
  public static void grantOnce(String socketPath, Runnable atEnd) throws IOException {
    ServerSocketChannel listener = RunnerServer.listen(socketPath);
    Thread.ofPlatform().name("runner-lease").daemon().start(() -> grant(listener, atEnd));
  }

  private static void grant(ServerSocketChannel listener, Runnable atEnd) {
    try (SocketChannel holder = acceptOnly(listener)) {
      announceReady(holder);
      awaitEnd(holder);
    } catch (IOException failure) {
      System.err.println("bot runner: lease ended: " + failure.getClass().getName());
    } finally {
      atEnd.run();
    }
  }

  private static SocketChannel acceptOnly(ServerSocketChannel listener) throws IOException {
    try (listener) {
      return listener.accept();
    }
  }

  private static void announceReady(SocketChannel holder) throws IOException {
    ByteBuffer line = StandardCharsets.US_ASCII.encode(RunnerHandshake.READY_LINE + "\n");
    while (line.hasRemaining()) {
      holder.write(line);
    }
  }

  private static void awaitEnd(SocketChannel holder) throws IOException {
    ByteBuffer ignored = ByteBuffer.allocate(DISCARDED_AT_ONCE);
    while (holder.read(ignored) >= 0) {
      ignored.clear();
    }
  }
}
