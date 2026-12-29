package io.github.petarnenov.millisecondauction.api.configuration.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.LogCapture;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 1, unit = TimeUnit.MINUTES)
class MatchExecutorTest {

  // Long enough that a match which does end is never given up on.
  private static final Duration END_TIMEOUT = Duration.ofSeconds(30);

  private final MatchExecutor executor = new MatchExecutor(END_TIMEOUT);
  private final List<String> steps = new CopyOnWriteArrayList<>();
  private final CountDownLatch started = new CountDownLatch(1);
  private final CountDownLatch release = new CountDownLatch(1);

  @Test
  void playsOneMatchAtATimeInTheOrderTheyWereHandedOver() throws InterruptedException {
    var threads = new CopyOnWriteArrayList<String>();
    var played = new CountDownLatch(3);
    executor.execute(() -> {
      awaitRelease();
      record(threads, "first", played);
    });
    executor.execute(() -> record(threads, "second", played));
    executor.execute(() -> record(threads, "third", played));
    release.countDown();

    assertTrue(played.await(30, TimeUnit.SECONDS));
    executor.close();

    assertEquals(List.of("first", "second", "third"), steps);
    assertEquals(List.of("match-player-0 true"), threads.stream().distinct().toList());
  }

  @Test
  void interruptsTheRunningMatchAndDropsTheWaitingOne() throws InterruptedException {
    executor.execute(() -> {
      started.countDown();
      awaitRelease();
    });
    executor.execute(() -> steps.add("waiting match played"));
    assertTrue(started.await(30, TimeUnit.SECONDS));

    executor.close();

    assertEquals(List.of("interrupted"), steps);
  }

  @Test
  void stopsWaitingForAMatchThatDoesNotEnd() throws InterruptedException {
    var impatient = new MatchExecutor(Duration.ofMillis(100));
    impatient.execute(() -> {
      started.countDown();
      while (release.getCount() > 0) {
        Thread.onSpinWait();
      }
    });
    assertTrue(started.await(30, TimeUnit.SECONDS));

    try (var log = new LogCapture()) {
      impatient.close();

      assertTrue(log.text().contains("The running match did not end in time"));
    } finally {
      release.countDown();
    }
  }

  @Test
  void keepsTheInterruptOfAThreadThatClosesIt() throws InterruptedException {
    executor.execute(() -> {
      started.countDown();
      while (release.getCount() > 0) {
        Thread.onSpinWait();
      }
    });
    assertTrue(started.await(30, TimeUnit.SECONDS));
    Thread.currentThread().interrupt();

    executor.close();
    boolean interrupted = Thread.interrupted();
    release.countDown();

    assertTrue(interrupted);
  }

  private void record(List<String> threads, String step, CountDownLatch played) {
    var thread = Thread.currentThread();
    threads.add(thread.getName() + " " + thread.isVirtual());
    steps.add(step);
    played.countDown();
  }

  private void awaitRelease() {
    try {
      release.await();
    } catch (InterruptedException interrupted) {
      steps.add("interrupted");
    }
  }
}
