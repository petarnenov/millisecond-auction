package io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease.FakeLeaseServer.awaitEnd;
import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease.FakeLeaseServer.send;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.LeasedRunnerSettings;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.Runner;
import java.io.IOException;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** How a lease is taken, waited for and given up, told with a fake runner side. */
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class LeasedRunnerStartTest {

  private static final Duration LONG_TIMEOUT = Duration.ofMinutes(5);
  private static final Duration SHORT_TIMEOUT = Duration.ofSeconds(1);
  private static final long DEADLINE_SECONDS = 30;
  private static final String READY = "READY\n";

  @AutoClose private final SocketDirectory sockets = SocketDirectory.create();

  @Test
  void waitsForASocketThatAppearsOnlyAfterTheStartBegan() throws Exception {
    var start = new Start(LONG_TIMEOUT);
    start.awaitFrame("pause");

    try (var server = new FakeLeaseServer(sockets.lease());
        var connection = server.accept()) {
      send(connection, READY);
      try (var runner = start.runner()) {
        assertTrue(runner.isAlive());
        connection.shutdownOutput();
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "REA"})
  void asksAgainWhenTheConnectionEndsBeforeItIsReady(String sent) throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      var start = new Start(LONG_TIMEOUT);
      try (var dying = server.accept()) {
        send(dying, sent);
      }

      try (var connection = server.accept()) {
        send(connection, "REA");
        send(connection, "DY\n");
        try (var runner = start.runner()) {
          assertTrue(runner.isAlive());
          connection.shutdownOutput();
        }
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"HELLO\n", "READY\r"})
  void failsAtOnceOnAnotherFirstLine(String line) throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      var start = new Start(LONG_TIMEOUT);
      try (var connection = server.accept()) {
        send(connection, line);

        assertInstanceOf(IOException.class, start.failure());
        awaitEnd(connection);
      }
    }
  }

  @Test
  void failsAtTheDeadlineWhenTheRunnerStaysSilent() throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      long began = System.nanoTime();
      var start = new Start(SHORT_TIMEOUT);
      try (var connection = server.accept()) {
        assertInstanceOf(IOException.class, start.failure());

        assertWaitedFor(SHORT_TIMEOUT, began);
        awaitEnd(connection);
      }
    }
  }

  @Test
  void failsAtTheDeadlineWhenThereIsNoRunner() throws Exception {
    long began = System.nanoTime();
    var start = new Start(SHORT_TIMEOUT);

    assertInstanceOf(IOException.class, start.failure());

    assertWaitedFor(SHORT_TIMEOUT, began);
  }

  @Test
  void endsTheWaitForARunnerOnAnInterrupt() throws Exception {
    var start = new Start(LONG_TIMEOUT);
    start.awaitFrame("pause");

    start.caller.interrupt();

    assertInstanceOf(InterruptedException.class, start.failure());
  }

  @Test
  void endsTheWaitForTheReadyLineOnAnInterrupt() throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      var start = new Start(LONG_TIMEOUT);
      try (var connection = server.accept()) {
        start.awaitFrame("awaitReadyLine");

        start.caller.interrupt();

        assertInstanceOf(InterruptedException.class, start.failure());
        awaitEnd(connection);
      }
    }
  }

  @Test
  void isNoLongerAliveWhenTheRunnerEndsTheConnection() throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      var start = new Start(LONG_TIMEOUT);
      var connection = server.accept();
      send(connection, READY);
      try (var runner = start.runner()) {
        connection.close();

        assertFalse(runner.isAlive());
      }
    }
  }

  @Test
  void canBeClosedTwice() throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      var start = new Start(LONG_TIMEOUT);
      try (var connection = server.accept()) {
        send(connection, READY);
        var runner = start.runner();
        var runnerSide = new FutureTask<Void>(() -> endAfterTheHolder(connection));
        Thread.ofPlatform().start(runnerSide);

        runner.close();

        assertDoesNotThrow(runner::close);
        assertFalse(runner.isAlive());
        runnerSide.get(DEADLINE_SECONDS, TimeUnit.SECONDS);
      }
    }
  }

  @Test
  void waitsThroughAnInterruptForTheRunnerToEndItsSide() throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      var start = new Start(LONG_TIMEOUT);
      try (var connection = server.accept()) {
        send(connection, READY);
        var runner = start.runner();
        var close =
            new FutureTask<>(() -> {
              Thread.currentThread().interrupt();
              runner.close();
              return Thread.currentThread().isInterrupted();
            });
        var closer = Thread.ofPlatform().start(close);
        awaitEnd(connection);

        assertFalse(
            closer.join(Duration.ofMillis(500)), "close returned before the runner's side ended");
        connection.shutdownOutput();

        assertTrue(close.get(DEADLINE_SECONDS, TimeUnit.SECONDS), "the interrupt was lost");
      }
    }
  }

  @Test
  void givesUpTheLeaseOfARunnerThatDoesNotEndItsSide() throws Exception {
    try (var server = new FakeLeaseServer(sockets.lease())) {
      var start = new Start(SHORT_TIMEOUT);
      try (var connection = server.accept()) {
        send(connection, READY);
        var runner = start.runner();
        long began = System.nanoTime();

        runner.close();

        assertWaitedFor(SHORT_TIMEOUT, began);
        assertFalse(runner.isAlive());
        awaitEnd(connection);
      }
    }
  }

  static Stream<Duration> timeoutsThatAreNotPositive() {
    return Stream.of(Duration.ZERO, Duration.ofSeconds(-1));
  }

  @ParameterizedTest
  @MethodSource("timeoutsThatAreNotPositive")
  void refusesAStartTimeoutThatIsNotPositive(Duration timeout) {
    assertThrows(
        IllegalArgumentException.class, () -> new LeasedRunnerSettings(sockets.path(), timeout));
  }

  private static Void endAfterTheHolder(SocketChannel connection) throws IOException {
    awaitEnd(connection);
    connection.close();
    return null;
  }

  private static void assertWaitedFor(Duration timeout, long began) {
    var waited = Duration.ofNanos(System.nanoTime() - began);
    assertTrue(waited.compareTo(timeout) >= 0, waited.toString());
    assertTrue(waited.compareTo(Duration.ofSeconds(DEADLINE_SECONDS)) < 0, waited.toString());
  }

  /** A start on a thread of its own. */
  private final class Start {

    private final FutureTask<Runner> task;
    private final Thread caller;

    Start(Duration timeout) {
      var settings = new LeasedRunnerSettings(sockets.path(), timeout);
      task = new FutureTask<>(settings::start);
      caller = Thread.ofPlatform().start(task);
    }

    Runner runner() throws Exception {
      return task.get(DEADLINE_SECONDS, TimeUnit.SECONDS);
    }

    Throwable failure() {
      return assertThrows(ExecutionException.class, this::runner).getCause();
    }

    void awaitFrame(String method) {
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(DEADLINE_SECONDS);
      while (Stream.of(caller.getStackTrace())
          .noneMatch(frame -> frame.getMethodName().equals(method))) {
        assertTrue(caller.isAlive(), "the start ended without waiting");
        assertTrue(System.nanoTime() < deadline, "the start was never seen in " + method);
        Thread.onSpinWait();
      }
    }
  }
}
