package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.ByteArrayOutputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** What the port makes of answers that a well-behaved runner never gives. */
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class ScriptedRunnerTest {

  private static final int VERSION = 1;
  private static final int DECIDED = 1;
  private static final int FAILED = 2;

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  private interface Script {
    void write(DataOutput out) throws IOException;
  }

  static Stream<Arguments> unusableAnswers() {
    return Stream.of(
        answer("closed connection", out -> {}),
        answer(
            "truncated",
            out -> {
              out.writeByte(VERSION);
              out.writeByte(DECIDED);
              out.writeInt(1);
            }),
        answer(
            "wrong version",
            out -> {
              out.writeByte(2);
              out.writeByte(FAILED);
              out.writeByte(1);
              out.writeLong(1);
            }),
        answer("unknown kind", out -> out.write(new byte[] {VERSION, 9})),
        answer("unknown reason", out -> out.write(new byte[] {VERSION, FAILED, 9})),
        answer("negative bid count", out -> bidCount(out, -1)),
        answer("too many bids", out -> bidCount(out, 16_385)),
        answer("negative memory length", out -> memoryLength(out, -1)),
        answer("too long memory", out -> memoryLength(out, 4_097)),
        answer("negative statement count", out -> statements(out, -1)),
        answer("too many statements", out -> statements(out, 100_001)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unusableAnswers")
  void voidsTheMatchAndEndsTheProcess(String name, String answer) throws IOException {
    var port = port(answer);

    var voided =
        assertThrows(MatchVoidedException.class, () -> port.decide(List.of(Matches.view())));

    assertEquals("The match is void: a decision of a round is unknown", voided.getMessage());
    assertEquals(0, ProcessHandle.current().children().filter(ProcessHandle::isAlive).count());
    assertEquals(List.of(), workspace.leftOvers());
  }

  // The control of the answers above: the same peer with a well-formed answer.
  @Test
  void takesTheBidsOfAWellFormedAnswer() throws IOException {
    var port =
        port(
            hex(out -> {
              out.writeByte(VERSION);
              out.writeByte(DECIDED);
              out.writeInt(1);
              out.writeInt(1);
              out.writeLong(9);
              out.writeInt(0);
              out.writeLong(100_000);
            }));

    var decisions = port.decide(List.of(Matches.view()));

    var expected = new Decision.Bids(List.of(new Bid(new JobId(1), 9)), 100_000);
    assertEquals(Map.of(new BotId(1), expected), decisions);
  }

  @Test
  void countsAJobNumberBelowOneAsInvalidOutput() throws IOException {
    var port =
        port(
            hex(out -> {
              out.writeByte(VERSION);
              out.writeByte(DECIDED);
              out.writeInt(2);
              out.writeInt(1);
              out.writeLong(9);
              out.writeInt(0);
              out.writeLong(9);
              out.writeInt(0);
              out.writeLong(7);
            }));

    var decisions = port.decide(List.of(Matches.view()));

    var expected = new Decision.Failed(DecisionFailure.INVALID_OUTPUT, 7);
    assertEquals(Map.of(new BotId(1), expected), decisions);
  }

  private RunnerDecisionPort port(String answer) {
    String classPath =
        Stream.of(FakeRunner.class, RunnerHandshake.class)
            .map(ScriptedRunnerTest::codeSourceOf)
            .reduce((left, right) -> left + File.pathSeparator + right)
            .orElseThrow();
    var command =
        List.of(RunnerWorkspace.JAVA, "-cp", classPath, FakeRunner.class.getName(), answer);
    var host = workspace.host(command, Duration.ofMinutes(1));
    return new RunnerDecisionPort(host, bots(new StrategySource("any")));
  }

  private static String codeSourceOf(Class<?> type) {
    return Path.of(type.getProtectionDomain().getCodeSource().getLocation().getPath()).toString();
  }

  private static Arguments answer(String name, Script script) {
    return Arguments.of(name, hex(script));
  }

  private static String hex(Script script) {
    var bytes = new ByteArrayOutputStream();
    try {
      script.write(new DataOutputStream(bytes));
    } catch (IOException impossible) {
      throw new AssertionError(impossible);
    }
    return HexFormat.of().formatHex(bytes.toByteArray());
  }

  private static void bidCount(DataOutput out, int count) throws IOException {
    out.writeByte(VERSION);
    out.writeByte(DECIDED);
    out.writeInt(count);
  }

  private static void memoryLength(DataOutput out, int length) throws IOException {
    bidCount(out, 0);
    out.writeInt(length);
  }

  private static void statements(DataOutput out, long statements) throws IOException {
    out.write(new byte[] {VERSION, FAILED, 1});
    out.writeLong(statements);
  }
}
