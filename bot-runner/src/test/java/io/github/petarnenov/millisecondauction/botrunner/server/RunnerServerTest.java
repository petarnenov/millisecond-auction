package io.github.petarnenov.millisecondauction.botrunner.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.SocketException;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class RunnerServerTest {

  private static final int THREADS = 2;
  private static final int WAITING_CALLS = 256;
  private static final int BACKLOG = 128;
  private static final int ANSWER = 7;

  private final CountDownLatch release = new CountDownLatch(1);
  private final CountDownLatch poolBusy = new CountDownLatch(THREADS);
  private final AtomicInteger running = new AtomicInteger();
  private final AtomicInteger mostRunning = new AtomicInteger();

  @Test
  void neverRunsMoreCallsThanThePoolHas() throws Exception {
    try (var runner = serving(THREADS)) {
      List<SocketChannel> clients = connect(runner, 10 * THREADS);
      assertTrue(poolBusy.await(60, TimeUnit.SECONDS));
      release.countDown();

      assertAllAnswered(clients);
      assertEquals(THREADS, mostRunning.get());
    } finally {
      release.countDown();
    }
  }

  @Test
  void answersAsManyCallsAtOnceAsPoolQueueAndBacklogHold() throws Exception {
    try (var runner = serving(THREADS)) {
      List<SocketChannel> clients = fillPoolAndQueue(runner, THREADS);
      // Nothing is accepted now, so these connections can wait only in the backlog.
      clients.addAll(connect(runner, BACKLOG));
      release.countDown();

      assertAllAnswered(clients);
    } finally {
      release.countDown();
    }
  }

  @Test
  void endsServingWhenTheListenerIsClosed() throws Exception {
    release.countDown();
    try (var runner = serving(THREADS)) {
      assertAllAnswered(connect(runner, 1));

      runner.closeListener();

      runner.awaitEndOfServe();
    }
  }

  @Test
  void closesTheWaitingConnectionWhenInterruptedWithAFullQueue()
      throws IOException, InterruptedException, ExecutionException, TimeoutException {
    try (var runner = serving(1)) {
      List<SocketChannel> clients = fillPoolAndQueue(runner, 1);

      runner.acceptor().interrupt();

      assertEquals(-1, clients.getLast().read(ByteBuffer.allocate(1)));
      runner.awaitEndOfServe();
    } finally {
      release.countDown();
    }
  }

  private ServingRunner serving(int threads) throws IOException {
    Consumer<SocketChannel> calls = this::answerOnceReleased;
    return new ServingRunner(new RunnerServer(calls, new PoolSize(threads)));
  }

  private void answerOnceReleased(SocketChannel connection) {
    mostRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
    poolBusy.countDown();
    try (connection) {
      release.await();
      running.decrementAndGet();
      connection.write(ByteBuffer.wrap(new byte[] {ANSWER}));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private static List<SocketChannel> connect(ServingRunner runner, int calls) throws IOException {
    List<SocketChannel> clients = new ArrayList<>(calls);
    for (int call = 0; call < calls; call++) {
      clients.add(runner.connect());
    }
    return clients;
  }

  // The pool runs calls, the queue holds the next ones and the accepting thread holds the last.
  private static List<SocketChannel> fillPoolAndQueue(ServingRunner runner, int threads)
      throws IOException {
    int calls = threads + WAITING_CALLS + 1;
    List<SocketChannel> clients = new ArrayList<>(calls);
    for (int call = 0; call < calls; call++) {
      clients.add(connectOnceThereIsRoom(runner));
    }
    awaitBlockedOnTheFullQueue(runner.acceptor());
    return clients;
  }

  // A late accepting thread lets the backlog overrun, which refuses the connection.
  private static SocketChannel connectOnceThereIsRoom(ServingRunner runner) throws IOException {
    while (true) {
      try {
        return runner.connect();
      } catch (SocketException full) {
        if (Thread.currentThread().isInterrupted()) {
          throw full;
        }
        Thread.onSpinWait();
      }
    }
  }

  private static void awaitBlockedOnTheFullQueue(Thread acceptor) {
    while (Arrays.stream(acceptor.getStackTrace()).noneMatch(RunnerServerTest::isQueuePut)) {
      assertFalse(Thread.currentThread().isInterrupted(), "the queue never filled");
      Thread.onSpinWait();
    }
  }

  private static boolean isQueuePut(StackTraceElement frame) {
    return frame.getClassName().equals(ArrayBlockingQueue.class.getName())
        && frame.getMethodName().equals("put");
  }

  private static void assertAllAnswered(List<SocketChannel> clients) throws IOException {
    for (SocketChannel client : clients) {
      var answer = ByteBuffer.allocate(1);
      assertEquals(1, client.read(answer));
      assertEquals(ANSWER, answer.get(0));
    }
  }
}
