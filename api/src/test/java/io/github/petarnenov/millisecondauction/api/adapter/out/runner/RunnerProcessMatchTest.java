package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.strategy;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Matches that the engine plays against a real runner process. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class RunnerProcessMatchTest {

  private static final int SOURCE_LIMIT = 65_536;

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @Test
  void carriesBidsAndMemoryAcrossTheProcessBoundary() {
    var counter = strategy("match/counter");

    var log = play(workspace.botRunnerHost(), bots(counter, counter));

    assertEquals(List.of(1L, 2L, 3L), Matches.pricesOf(log, 1));
    assertEquals(List.of(1L, 2L, 3L), Matches.pricesOf(log, 2));
  }

  @Test
  void writesTheSameLogForTheSameSeed() {
    var counter = strategy("match/counter");
    var sources = bots(counter, strategy("match/throws"), strategy("match/endless"), counter);

    var first = play(workspace.botRunnerHost(), sources);
    var second = play(workspace.botRunnerHost(), sources);

    assertArrayEquals(Matches.serialized(first), Matches.serialized(second));
  }

  @Test
  void countsEveryBrokenStrategyAsAFailedTurnAndPlaysOn() {
    var sources =
        bots(
            strategy("match/counter"),
            strategy("match/endless"),
            strategy("match/throws"),
            strategy("match/invalid-output"),
            strategy("match/job-zero"),
            strategy("match/job-negative"),
            strategy("match/memory-exhaustion"),
            padded(strategy("match/counter"), SOURCE_LIMIT + 1));

    var log = play(workspace.botRunnerHost(), sources);

    assertEquals(
        Map.of(
            2, everyRound(DecisionFailure.LIMIT_EXCEEDED),
            3, everyRound(DecisionFailure.EXCEPTION),
            4, everyRound(DecisionFailure.INVALID_OUTPUT),
            5, everyRound(DecisionFailure.INVALID_OUTPUT),
            6, everyRound(DecisionFailure.INVALID_OUTPUT),
            7, everyRound(DecisionFailure.LIMIT_EXCEEDED),
            8, everyRound(DecisionFailure.LIMIT_EXCEEDED)),
        failuresByBot(log));
    assertEquals(List.of(1L, 2L, 3L), Matches.pricesOf(log, 1));
    assertEquals(3, Matches.payloads(log, EventPayload.BidSubmitted.class).size());
    assertEquals(1, Matches.payloads(log, EventPayload.MatchEnded.class).size());
  }

  @Test
  void runsASourceOfExactlyTheAllowedLength() {
    var longest = padded(strategy("match/counter"), SOURCE_LIMIT);

    var decision = decide(longest);

    var bids = assertInstanceOf(Decision.Bids.class, decision);
    assertEquals(List.of(new Bid(new JobId(1), 1)), bids.bids());
  }

  // Nothing is sent for such a source, so no process is started for it.
  @Test
  void sendsNothingForATooLongSource() {
    var tooLong = padded(strategy("match/counter"), SOURCE_LIMIT + 1);
    var host = workspace.host(List.of("/nonexistent/java"), RunnerSettings.DEFAULT_START_TIMEOUT);
    var port = new RunnerDecisionPort(host, bots(tooLong));

    var decisions = port.decide(List.of(Matches.view()));

    assertEquals(
        Map.of(new BotId(1), new Decision.Failed(DecisionFailure.LIMIT_EXCEEDED, 0)), decisions);
  }

  @Test
  void keepsTheMemoryOfABotAfterAFailedTurn() {
    var failing = strategy("match/throws-in-the-second-round");

    var log = play(workspace.botRunnerHost(), bots(failing, strategy("match/counter")));

    assertEquals(List.of(1L, 2L), Matches.pricesOf(log, 1));
  }

  @Test
  void keepsTheNewMemoryWhenTheEngineRefusesTheBids() {
    var invalid = strategy("match/invalid-bid-in-the-first-round");

    var log = play(workspace.botRunnerHost(), bots(invalid, strategy("match/counter")));

    assertEquals(List.of(2L, 3L), Matches.pricesOf(log, 1));
  }

  // The statements of each fixture are those that ran: a return, or a comment and a return.
  @ParameterizedTest
  @CsvSource({"match/job-zero,1", "match/job-negative,1"})
  void reportsAJobNumberBelowOneAsInvalidOutputWithItsStatements(String name, long statements) {
    var decision = decide(strategy(name));

    assertEquals(new Decision.Failed(DecisionFailure.INVALID_OUTPUT, statements), decision);
  }

  @Test
  void keepsTheScriptEngineOffTheClassPathOfTheApi() {
    assertThrows(ClassNotFoundException.class, () -> Class.forName("org.graalvm.polyglot.Engine"));
  }

  private Decision decide(StrategySource source) {
    var port = new RunnerDecisionPort(workspace.botRunnerHost(), bots(source));
    return port.decide(List.of(Matches.view())).get(new BotId(1));
  }

  private static EventLog play(RunnerHost host, Map<BotId, StrategySource> sources) {
    return Matches.play(new RunnerDecisionPort(host, sources), sources.size());
  }

  private static StrategySource padded(StrategySource source, int length) {
    String code = source.code() + "//";
    return new StrategySource(code + "x".repeat(length - code.length()));
  }

  private static List<DecisionFailure> everyRound(DecisionFailure reason) {
    return List.of(reason, reason, reason);
  }

  private static Map<Integer, List<DecisionFailure>> failuresByBot(EventLog log) {
    return Matches.payloads(log, EventPayload.DecisionFailed.class).stream()
        .collect(
            Collectors.groupingBy(
                failed -> failed.bot().number(),
                Collectors.mapping(EventPayload.DecisionFailed::reason, Collectors.toList())));
  }
}
