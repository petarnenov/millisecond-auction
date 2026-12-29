package io.github.petarnenov.millisecondauction.botrunner.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import java.io.IOException;
import java.net.SocketException;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class LeaseTest {

  private static final long DEADLINE_SECONDS = 30;
  // More than a socket buffers, so writing it ends only after the lease has read it.
  private static final int MORE_THAN_A_SOCKET_BUFFERS = 4 * 1024 * 1024;

  private final AtomicInteger ends = new AtomicInteger();
  private final AtomicReference<Thread> ending = new AtomicReference<>();
  private final CountDownLatch ended = new CountDownLatch(1);
  private Path directory;
  private Path socket;

  enum HolderEnd {
    SHUTS_DOWN_OUTPUT {
      @Override
      void end(SocketChannel holder) throws IOException {
        holder.shutdownOutput();
      }
    },
    CLOSES {
      @Override
      void end(SocketChannel holder) throws IOException {
        holder.close();
      }
    };

    abstract void end(SocketChannel holder) throws IOException;
  }

  @BeforeEach
  void createShortDirectory() throws IOException {
    // A socket path is short by nature, unlike the temporary directory of the tests.
    directory = Files.createTempDirectory(Path.of("/tmp"), "mab-");
    socket = directory.resolve("lease.sock");
  }

  @AfterEach
  void removeDirectory() throws IOException {
    Files.deleteIfExists(socket);
    Files.delete(directory);
  }

  @ParameterizedTest
  @EnumSource(HolderEnd.class)
  void runsTheActionOnceWhenTheHolderEndsTheConnection(HolderEnd holderEnd) throws Exception {
    grant();
    try (SocketChannel holder = connect()) {
      assertEquals(readyLine(), readLine(holder));

      holderEnd.end(holder);

      awaitAction();
      assertEquals(1, ends.get());
    }
  }

  @Test
  void ignoresWhatTheHolderSendsAndKeepsTheLease() throws Exception {
    grant();
    try (SocketChannel holder = connect()) {
      assertEquals(readyLine(), readLine(holder));

      var bytes = ByteBuffer.allocate(MORE_THAN_A_SOCKET_BUFFERS);
      while (bytes.hasRemaining()) {
        holder.write(bytes);
      }

      assertEquals(0, ends.get(), "the lease ended while it was held");
      holder.shutdownOutput();
      assertEquals(-1, holder.read(ByteBuffer.allocate(1)), "the holder was answered");
      awaitAction();
    }
  }

  @Test
  void refusesASecondConnection() throws Exception {
    grant();
    try (SocketChannel holder = connect()) {
      assertEquals(readyLine(), readLine(holder));

      assertThrows(SocketException.class, () -> connect().close());

      assertEquals(0, ends.get(), "the refused connection ended the lease");
      holder.shutdownOutput();
      awaitAction();
    }
  }

  @Test
  void runsTheActionWhenTheLeaseCannotBeGranted() throws Exception {
    grant();

    // Closes the listener under the waiting accept.
    leaseThread().interrupt();

    awaitAction();
    assertEquals(1, ends.get());
  }

  @Test
  void runsNoActionWhenTheSocketCannotBeOpened() {
    var unusable = directory.resolve("missing").resolve("lease.sock").toString();

    assertThrows(IOException.class, () -> Lease.grantOnce(unusable, this::countEnd));

    assertEquals(0, ends.get());
  }

  private void grant() throws IOException {
    Lease.grantOnce(socket.toString(), this::countEnd);
  }

  private void countEnd() {
    ends.incrementAndGet();
    ending.set(Thread.currentThread());
    ended.countDown();
  }

  // The thread of the lease is done afterwards, so no further run of the action can follow.
  private void awaitAction() throws InterruptedException {
    assertTrue(ended.await(DEADLINE_SECONDS, TimeUnit.SECONDS), "the action did not run");
    assertTrue(ending.get().join(java.time.Duration.ofSeconds(DEADLINE_SECONDS)));
  }

  private SocketChannel connect() throws IOException {
    return SocketChannel.open(UnixDomainSocketAddress.of(socket));
  }

  private static Thread leaseThread() {
    return Thread.getAllStackTraces().keySet().stream()
        .filter(thread -> thread.getName().equals("runner-lease"))
        .findFirst()
        .orElseThrow();
  }

  private static String readyLine() {
    return RunnerHandshake.READY_LINE + "\n";
  }

  private static String readLine(SocketChannel holder) throws IOException {
    var line = ByteBuffer.allocate(readyLine().length());
    while (line.hasRemaining() && holder.read(line) >= 0) {
      // Until the line is complete.
    }
    return new String(line.array(), 0, line.position(), StandardCharsets.US_ASCII);
  }
}
