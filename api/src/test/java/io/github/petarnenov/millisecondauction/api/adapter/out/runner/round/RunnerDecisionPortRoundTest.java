package io.github.petarnenov.millisecondauction.api.adapter.out.runner.round;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.Matches;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace;
import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.job.OpenJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** The calls of a round are made at once, and the round waits for every one of them. */
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class RunnerDecisionPortRoundTest {

  private static final int BOTS = 3;

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @TempDir private Path files;

  @Test
  void asksForAllBotsAtOnceAndReturnsOnlyAfterTheLastAnswer() throws Exception {
    var gate = Files.createDirectory(files.resolve("gate"));
    var port = port("ordered", gate);
    var views = IntStream.rangeClosed(1, BOTS).mapToObj(RunnerDecisionPortRoundTest::view).toList();

    var round = CompletableFuture.supplyAsync(() -> port.decide(views));
    awaitFile(gate.resolve("held"), round);
    assertFalse(round.isDone(), "the round ended before its last answer");
    Files.createFile(gate.resolve("release"));

    var expected = Map.of(new BotId(1), bid(1), new BotId(2), bid(2), new BotId(3), bid(3));
    assertEquals(expected, round.get(1, TimeUnit.MINUTES));
  }

  @Test
  void givesTheSameLogWhenTheAnswersCompleteInAnotherOrder() throws IOException {
    var released = Files.createDirectory(files.resolve("released"));
    Files.createFile(released.resolve("release"));

    var ordered = Matches.play(port("ordered", released), BOTS);
    var reversed = Matches.play(port("reversed", released), BOTS);

    assertEquals(BOTS * 3, Matches.payloads(ordered, EventPayload.BidSubmitted.class).size());
    assertArrayEquals(Matches.serialized(ordered), Matches.serialized(reversed));
  }

  private RunnerDecisionPort port(String order, Path gate) {
    var classPath =
        Stream.of(GatheringRunner.class, RunnerHandshake.class)
            .map(type -> type.getProtectionDomain().getCodeSource().getLocation().getPath())
            .map(location -> Path.of(location).toString())
            .reduce((left, right) -> left + File.pathSeparator + right)
            .orElseThrow();
    var command =
        List.of(
            RunnerWorkspace.JAVA,
            "-cp",
            classPath,
            GatheringRunner.class.getName(),
            Integer.toString(BOTS),
            order,
            gate.toString());
    var host = workspace.host(command, Duration.ofMinutes(1));
    var sources = bots(new StrategySource("1"), new StrategySource("2"), new StrategySource("3"));
    return new RunnerDecisionPort(host, sources, Duration.ofSeconds(30));
  }

  private static void awaitFile(Path file, CompletableFuture<?> round) {
    var deadline = Instant.now().plus(Duration.ofSeconds(60));
    while (!Files.exists(file)) {
      if (round.isDone()) {
        round.join();
      }
      assertTrue(Instant.now().isBefore(deadline), "the calls did not arrive together");
      Thread.onSpinWait();
    }
  }

  private static BotView view(int bot) {
    var job = OpenJob.of(new Job(new JobId(1), 1, 5, 50));
    return new BotView(new BotId(bot), 1, 100, 1, List.of(job), OptionalLong.empty());
  }

  private static Decision bid(long price) {
    return new Decision.Bids(List.of(new Bid(new JobId(1), price)), 1);
  }
}
