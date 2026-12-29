package io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.strategy;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.LeasedRunnerSettings;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.Matches;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerHost;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The host and the decision port with the real runner process, held through its lease. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class LeasedRunnerTest {

  private static final long DEADLINE_SECONDS = 60;
  private static final int BOTS = 2;

  private final SocketDirectory sockets = SocketDirectory.create();
  private final LeasedRunnerProcess runner = new LeasedRunnerProcess(sockets.path());
  private final RunnerHost host = new RunnerHost(new LeasedRunnerSettings(sockets.path()));

  @AfterEach
  void release() throws IOException {
    host.close();
    runner.close();
    sockets.close();
  }

  @Test
  void answersTheSameAsAChildProcessRunner() throws IOException {
    try (var workspace = new RunnerWorkspace()) {
      var overAChild = Matches.play(port(workspace.botRunnerHost(), counter()), BOTS);

      var overTheLease = Matches.play(port(host, counter()), BOTS);

      assertArrayEquals(Matches.serialized(overAChild), Matches.serialized(overTheLease));
    }
  }

  @Test
  void voidsAnUncancellableCallAndGivesTheNextMatchANewProcess() throws Exception {
    playsAMatch();
    var stuckRunner = runner.running();
    var stuck =
        new RunnerDecisionPort(
            host,
            bots(strategy("match/uncancellable"), strategy("match/uncancellable")),
            Duration.ofSeconds(3));

    assertThrows(MatchVoidedException.class, () -> Matches.play(stuck, BOTS));

    awaitExit(stuckRunner);
    playsAMatch();
    assertNotEquals(stuckRunner.pid(), runner.running().pid());
  }

  @Test
  void voidsAMatchWhoseRunnerIsKilledDuringACall() throws Exception {
    playsAMatch();
    var killed = runner.running();
    var stuck =
        new RunnerDecisionPort(
            host,
            bots(strategy("match/uncancellable"), strategy("match/uncancellable")),
            Duration.ofMinutes(5));
    var match = new FutureTask<>(() -> Matches.play(stuck, BOTS));
    var caller = Thread.ofPlatform().start(match);
    awaitOutstandingCall(caller);

    killed.destroyForcibly();

    var failure =
        assertThrows(ExecutionException.class, () -> match.get(DEADLINE_SECONDS, TimeUnit.SECONDS));
    assertInstanceOf(MatchVoidedException.class, failure.getCause());
  }

  @Test
  void replacesARunnerThatDiedBetweenCalls() throws Exception {
    playsAMatch();
    var dead = runner.running();
    dead.destroyForcibly();
    awaitExit(dead);

    playsAMatch();

    assertNotEquals(dead.pid(), runner.running().pid());
  }

  @Test
  void endsTheRunnerProcessWhenTheHostIsClosed() throws Exception {
    playsAMatch();
    var leased = runner.running();

    host.close();

    awaitExit(leased);
    assertFalse(leased.isAlive());
  }

  private void playsAMatch() {
    Matches.play(port(host, counter()), BOTS);
  }

  private static RunnerDecisionPort port(RunnerHost host, StrategySource source) {
    return new RunnerDecisionPort(host, bots(source, source));
  }

  private static StrategySource counter() {
    return strategy("match/counter");
  }

  private static void awaitExit(ProcessHandle process)
      throws InterruptedException, ExecutionException, TimeoutException {
    process.onExit().get(DEADLINE_SECONDS, TimeUnit.SECONDS);
  }

  // The port waits in invokeAll exactly while requests are with the runner.
  private static void awaitOutstandingCall(Thread caller) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(DEADLINE_SECONDS);
    while (caller.isAlive()
        && Stream.of(caller.getStackTrace())
            .noneMatch(frame -> frame.getMethodName().equals("invokeAll"))) {
      assertTrue(System.nanoTime() < deadline, "no call was seen waiting for the runner");
      Thread.onSpinWait();
    }
  }
}
