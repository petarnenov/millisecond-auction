package io.github.petarnenov.millisecondauction.api.configuration.match;

import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Plays one match at a time, in the order in which the matches are handed over. */
final class MatchExecutor implements Executor, AutoCloseable {

  private static final Logger LOG = LoggerFactory.getLogger(MatchExecutor.class);

  private final ThreadPoolExecutor player =
      new ThreadPoolExecutor(
          1,
          1,
          0,
          TimeUnit.SECONDS,
          new LinkedBlockingQueue<>(),
          Thread.ofVirtual().name("match-player-", 0).factory());

  private final Duration endTimeout;

  MatchExecutor(Duration endTimeout) {
    this.endTimeout = endTimeout;
  }

  @Override
  public void execute(Runnable match) {
    player.execute(match);
  }

  /** Drops the waiting matches, interrupts the running one and waits a while for its end. */
  @Override
  public void close() {
    player.shutdownNow();
    try {
      if (!player.awaitTermination(endTimeout.toNanos(), TimeUnit.NANOSECONDS)) {
        LOG.warn("The running match did not end in time");
      }
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }
}
