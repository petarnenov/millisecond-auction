package io.github.petarnenov.millisecondauction.api.application.live;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The lines of one event log in the order of their sequence numbers. Lines are only appended, until
 * the feed ends once, either finished or aborted. One thread appends and any number read.
 */
public final class MatchFeed {

  private enum State {
    OPEN,
    FINISHED,
    ABORTED
  }

  private final Lock lock = new ReentrantLock();
  private final Condition changed = lock.newCondition();
  private final List<String> lines = new ArrayList<>();
  private State state = State.OPEN;

  MatchFeed() {}

  /** A finished feed of a whole log. */
  public static MatchFeed finished(List<String> log) {
    MatchFeed feed = new MatchFeed();
    log.forEach(feed::append);
    feed.finish();
    return feed;
  }

  public void append(String line) {
    lock.lock();
    try {
      if (state != State.OPEN) {
        throw new IllegalStateException("A feed that has ended takes no more lines");
      }
      lines.add(line);
      changed.signalAll();
    } finally {
      lock.unlock();
    }
  }

  /** A viewer of this feed that starts at that sequence number, which starts at 1. */
  public EventStream from(long sequence) {
    return new EventStream(this, sequence);
  }

  void finish() {
    end(State.FINISHED);
  }

  void abort() {
    end(State.ABORTED);
  }

  /**
   * Waits until the line of that sequence number is there or the feed has ended. Empty means that
   * the feed finished before that line.
   */
  Optional<String> await(long sequence) throws InterruptedException {
    lock.lockInterruptibly();
    try {
      while (lines.size() < sequence && state == State.OPEN) {
        changed.await();
      }
      if (lines.size() >= sequence) {
        return Optional.of(lines.get(Math.toIntExact(sequence - 1)));
      }
      if (state == State.ABORTED) {
        throw new FeedAbortedException();
      }
      return Optional.empty();
    } finally {
      lock.unlock();
    }
  }

  private void end(State end) {
    lock.lock();
    try {
      if (state == State.OPEN) {
        state = end;
        changed.signalAll();
      }
    } finally {
      lock.unlock();
    }
  }
}
