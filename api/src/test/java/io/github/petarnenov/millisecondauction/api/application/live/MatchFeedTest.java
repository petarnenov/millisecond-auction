package io.github.petarnenov.millisecondauction.api.application.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** What the viewers of a feed read, and when they wait. */
@Timeout(value = 1, unit = TimeUnit.MINUTES)
class MatchFeedTest {

  private static final Duration DEADLINE = Duration.ofSeconds(30);

  private final LiveMatches liveMatches = new LiveMatches();
  private final UUID matchId = new UUID(5, 5);
  private final MatchFeed feed = liveMatches.open(matchId);

  /** A thread that reads once or to the end of a stream. */
  private record Reader<T>(Thread thread, CompletableFuture<T> result) {
    T get() throws InterruptedException, ExecutionException, TimeoutException {
      return result.get(DEADLINE.toSeconds(), TimeUnit.SECONDS);
    }
  }

  private interface Reading<T> {
    T read() throws InterruptedException;
  }

  @Test
  void everyReaderGetsEveryLineOnceAndInOrderWhileOneThreadAppends() throws Exception {
    var lines = IntStream.range(0, 10_000).mapToObj(Integer::toString).toList();
    var ready = new CountDownLatch(4);
    var readers = new ArrayList<Reader<List<String>>>();
    for (int reader = 0; reader < 4; reader++) {
      var stream = feed.from(1);
      readers.add(
          reader(() -> {
            ready.countDown();
            return readToTheEnd(stream);
          }));
    }
    assertTrue(ready.await(DEADLINE.toSeconds(), TimeUnit.SECONDS));

    lines.forEach(feed::append);
    liveMatches.finish(matchId);

    for (var reader : readers) {
      assertEquals(lines, reader.get());
    }
  }

  @Test
  void aReaderThatStartsInTheMiddleGetsTheRestAndWhatFollows() throws InterruptedException {
    List.of("one", "two", "three").forEach(feed::append);
    var stream = feed.from(3);
    feed.append("four");
    liveMatches.finish(matchId);

    assertEquals(List.of("three", "four"), readToTheEnd(stream));
    assertEquals(Optional.empty(), stream.next());
  }

  @Test
  void aReaderAheadOfTheFeedWaitsForExactlyItsLine() throws Exception {
    feed.append("one");
    var stream = feed.from(3);
    var reader = reader(stream::next);
    awaitWaiting(reader.thread());

    feed.append("two");
    awaitWaiting(reader.thread());
    assertFalse(reader.result().isDone());
    feed.append("three");

    assertEquals(Optional.of("three"), reader.get());
  }

  @Test
  void aReaderAheadOfTheEndGetsNothingWhenTheFeedFinishes() throws Exception {
    feed.append("one");
    var reader = reader(feed.from(3)::next);
    awaitWaiting(reader.thread());

    liveMatches.finish(matchId);

    assertEquals(Optional.empty(), reader.get());
  }

  @Test
  void aWaitingReaderLearnsOfTheAbort() throws InterruptedException {
    var reader = reader(feed.from(1)::next);
    awaitWaiting(reader.thread());

    liveMatches.abort(matchId);

    var failure = assertThrows(ExecutionException.class, reader::get);
    assertEquals(FeedAbortedException.class, failure.getCause().getClass());
  }

  @Test
  void reportsTheAbortOnlyAfterTheUnreadLines() throws InterruptedException {
    List.of("one", "two").forEach(feed::append);
    var stream = feed.from(1);

    liveMatches.abort(matchId);

    assertEquals(Optional.of("one"), stream.next());
    assertEquals(Optional.of("two"), stream.next());
    assertThrows(FeedAbortedException.class, stream::next);
  }

  @Test
  void takesNoLineAfterItFinished() {
    liveMatches.finish(matchId);

    assertThrows(IllegalStateException.class, () -> feed.append("late"));
  }

  @Test
  void takesNoLineAfterItWasAborted() {
    liveMatches.abort(matchId);

    assertThrows(IllegalStateException.class, () -> feed.append("late"));
  }

  @Test
  void keepsItsFirstEnd() throws InterruptedException {
    liveMatches.finish(matchId);
    feed.abort();

    assertEquals(Optional.empty(), feed.from(1).next());
  }

  @Test
  void anInterruptedWaitingReaderLeaves() throws InterruptedException {
    var reader = reader(feed.from(1)::next);
    awaitWaiting(reader.thread());

    reader.thread().interrupt();

    var failure = assertThrows(ExecutionException.class, reader::get);
    assertEquals(InterruptedException.class, failure.getCause().getClass());
  }

  @Test
  void aFinishedFeedOfAWholeLogTakesNoMoreLines() throws InterruptedException {
    var stored = MatchFeed.finished(List.of("one", "two"));

    assertEquals(List.of("one", "two"), readToTheEnd(stored.from(1)));
    assertThrows(IllegalStateException.class, () -> stored.append("three"));
  }

  private static <T> Reader<T> reader(Reading<T> reading) {
    var result = new CompletableFuture<T>();
    var thread =
        Thread.ofPlatform()
            .daemon()
            .start(() -> {
              try {
                result.complete(reading.read());
              } catch (InterruptedException | RuntimeException failure) {
                result.completeExceptionally(failure);
              }
            });
    return new Reader<>(thread, result);
  }

  // A thread that waits on the condition of the feed is parked without a time limit.
  private static void awaitWaiting(Thread thread) {
    var deadline = System.nanoTime() + DEADLINE.toNanos();
    while (thread.getState() != Thread.State.WAITING) {
      assertTrue(System.nanoTime() < deadline, "the reader does not wait");
      LockSupport.parkNanos(Duration.ofMillis(1).toNanos());
    }
  }

  private static List<String> readToTheEnd(EventStream stream) throws InterruptedException {
    var lines = new ArrayList<String>();
    for (var line = stream.next(); line.isPresent(); line = stream.next()) {
      lines.add(line.get());
    }
    return lines;
  }
}
