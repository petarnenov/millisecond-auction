package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.strategy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The life of the real runner process: replacement, voided matches and its end. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class RunnerLifecycleTest {

  private static final long DEADLINE_SECONDS = 60;

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  private final RunnerHost host = workspace.botRunnerHost();

  @Test
  void voidsAnUncancellableCallAndGivesTheNextMatchANewProcess()
      throws IOException, InterruptedException {
    var first = host.process();
    var stuck =
        new RunnerDecisionPort(host, bots(strategy("match/uncancellable")), Duration.ofSeconds(3));

    assertThrows(MatchVoidedException.class, () -> stuck.decide(List.of(Matches.view())));

    assertFalse(first.isAlive(), "the stuck runner is still alive");
    assertEquals(List.of(), liveChildren());
    assertBids(counter().decide(List.of(Matches.view())));
  }

  @Test
  void voidsAMatchWhoseRunnerIsKilledDuringACall()
      throws InterruptedException, ExecutionException, TimeoutException {
    assertBids(counter().decide(List.of(Matches.view())));
    var runner = onlyChild();
    var stuck =
        new RunnerDecisionPort(host, bots(strategy("match/uncancellable")), Duration.ofMinutes(5));
    var call = new FutureTask<>(() -> stuck.decide(List.of(Matches.view())));
    var caller = Thread.ofPlatform().start(call);
    awaitOutstandingCall(caller);

    runner.destroyForcibly();

    var failure =
        assertThrows(ExecutionException.class, () -> call.get(DEADLINE_SECONDS, TimeUnit.SECONDS));
    assertInstanceOf(MatchVoidedException.class, failure.getCause());
  }

  @Test
  void replacesARunnerThatDiedBetweenRounds()
      throws IOException, InterruptedException, ExecutionException, TimeoutException {
    var port = counter();
    assertBids(port.decide(List.of(Matches.view())));
    var dead = onlyChild();
    dead.destroyForcibly();
    dead.onExit().get(DEADLINE_SECONDS, TimeUnit.SECONDS);

    assertBids(port.decide(List.of(Matches.view())));

    assertNotEquals(dead.pid(), onlyChild().pid());
    assertEquals(1, workspace.leftOvers().size());
  }

  @Test
  void keepsTheReplacementWhenAnOlderRunnerIsRetiredLate()
      throws IOException, InterruptedException, ExecutionException, TimeoutException {
    var older = host.process();
    var dead = onlyChild();
    dead.destroyForcibly();
    dead.onExit().get(DEADLINE_SECONDS, TimeUnit.SECONDS);
    var replacement = host.process();

    host.retire(older);

    assertSame(replacement, host.process());
    assertEquals(1, liveChildren().size());
  }

  @Test
  void endsTheProcessAndRemovesItsDirectoryWhenClosed() throws IOException {
    assertBids(counter().decide(List.of(Matches.view())));
    var runner = onlyChild();

    host.close();

    assertFalse(runner.isAlive(), "the runner is still alive");
    assertEquals(List.of(), workspace.leftOvers());
  }

  @Test
  void startsNothingAfterItWasClosed() throws IOException {
    var port = counter();
    host.close();

    assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));

    assertEquals(List.of(), liveChildren());
    assertEquals(List.of(), workspace.leftOvers());
  }

  @Test
  void endsTheRunnerWhenItsParentDies()
      throws IOException, InterruptedException, ExecutionException, TimeoutException {
    var testClasses =
        Path.of(ParentOfRunner.class.getProtectionDomain().getCodeSource().getLocation().getPath());
    List<String> command =
        new ArrayList<>(
            List.of(
                RunnerWorkspace.JAVA,
                "-cp",
                testClasses.toString(),
                ParentOfRunner.class.getName()));
    command.addAll(RunnerWorkspace.botRunnerCommand());
    command.add(workspace.directory().resolve("s").toString());
    var parent = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
    ProcessHandle runner = null;
    try {
      runner = ProcessHandle.of(Long.parseLong(parent.inputReader().readLine())).orElseThrow();

      parent.getOutputStream().close();

      runner.onExit().get(DEADLINE_SECONDS, TimeUnit.SECONDS);
    } finally {
      parent.destroyForcibly();
      if (runner != null) {
        runner.destroyForcibly();
      }
    }
  }

  private RunnerDecisionPort counter() {
    return new RunnerDecisionPort(host, bots(strategy("match/counter")));
  }

  private static void assertBids(Map<BotId, Decision> decisions) {
    assertInstanceOf(Decision.Bids.class, decisions.get(new BotId(1)));
  }

  // The port waits in invokeAll exactly while requests are with the runner.
  private static void awaitOutstandingCall(Thread caller) {
    while (caller.isAlive()
        && Stream.of(caller.getStackTrace())
            .noneMatch(frame -> frame.getMethodName().equals("invokeAll"))) {
      Thread.onSpinWait();
    }
  }

  private static List<ProcessHandle> liveChildren() {
    return ProcessHandle.current().children().filter(ProcessHandle::isAlive).toList();
  }

  private static ProcessHandle onlyChild() {
    var children = liveChildren();
    assertEquals(1, children.size());
    return children.getFirst();
  }
}
