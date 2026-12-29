package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerHost;
import io.github.petarnenov.millisecondauction.api.application.match.DecisionPorts;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.context.annotation.Requires;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The real runner behind a gate: a match waits before the decisions of a closed round, so all
 * events of the earlier rounds are recorded and none of a later one. It also notes when the last
 * decision of each round was known. It exists only when a test asks for it.
 */
@Singleton
@Replaces(DecisionPorts.class)
@Requires(property = RoundGate.PROPERTY)
class RoundGate implements DecisionPorts {

  static final String PROPERTY = "test.round-gate";

  private static final Duration DEADLINE = Duration.ofSeconds(60);

  private final RunnerHost host;
  private final Map<Integer, Long> decidedAt = new ConcurrentHashMap<>();
  private final Lock lock = new ReentrantLock();
  private final Condition changed = lock.newCondition();
  private int firstClosedRound = Integer.MAX_VALUE;
  private int heldRound;
  private boolean failing;

  RoundGate(@Named("matches") RunnerHost host) {
    this.host = host;
  }

  @Override
  public DecisionPort open(Map<BotId, StrategySource> strategiesBySeat) {
    var runner = new RunnerDecisionPort(host, strategiesBySeat);
    return views -> {
      int round = views.getFirst().round();
      pass(round);
      var decisions = runner.decide(views);
      decidedAt.put(round, System.nanoTime());
      return decisions;
    };
  }

  /**
   * Closes the gate in front of this round and every later one. Only a hold from now on counts, so
   * a match that was held earlier cannot pass for the next one. No match may wait at this round or
   * a later one at the time of the call, since it would set the hold again and pass for the next.
   */
  void closeAt(int round) {
    change(() -> {
      firstClosedRound = round;
      heldRound = 0;
    });
  }

  void openAll() {
    change(() -> firstClosedRound = Integer.MAX_VALUE);
  }

  /** Voids the match that waits at the gate or comes to it next. */
  void fail() {
    change(() -> failing = true);
  }

  void awaitHeld(int round) {
    lock.lock();
    try {
      long left = DEADLINE.toNanos();
      while (heldRound != round) {
        if (left <= 0) {
          throw new AssertionError("no match came to round " + round);
        }
        left = changed.awaitNanos(left);
      }
    } catch (InterruptedException interrupted) {
      throw new IllegalStateException("interrupted", interrupted);
    } finally {
      lock.unlock();
    }
  }

  /** System.nanoTime at which the decisions of each round were known. */
  Map<Integer, Long> decidedAt() {
    return Map.copyOf(decidedAt);
  }

  private void pass(int round) {
    lock.lock();
    try {
      while (round >= firstClosedRound && !failing) {
        heldRound = round;
        changed.signalAll();
        if (!changed.await(DEADLINE.toSeconds(), TimeUnit.SECONDS)) {
          throw new MatchVoidedException(new IllegalStateException("the gate stayed closed"));
        }
      }
      if (failing) {
        failing = false;
        throw new MatchVoidedException(new IllegalStateException("the test voids the match"));
      }
    } catch (InterruptedException stopped) {
      Thread.currentThread().interrupt();
      throw new MatchVoidedException(stopped);
    } finally {
      lock.unlock();
    }
  }

  private void change(Runnable change) {
    lock.lock();
    try {
      change.run();
      changed.signalAll();
    } finally {
      lock.unlock();
    }
  }
}
