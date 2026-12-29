package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.bots;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** House bots that break a limit lose their turn like any other strategy. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class HouseBotLimitsTest {

  private static final String ENTRY = "export function decide(";

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  /** Each body runs the house bot first and then breaks one limit. */
  private enum Excess {
    STATEMENTS("original(input); while (true) {}"),
    MEMORY("original(input); new Array(2e8).fill(1); return { bids: [] };"),
    OUTPUT("return { ...original(input), memory: 'x'.repeat(5000) };");

    private final String body;

    Excess(String body) {
      this.body = body;
    }

    StrategySource of(HouseBot bot) {
      String code = bot.source().code();
      assertTrue(code.contains(ENTRY), "the house bot has another entry");
      return new StrategySource(
          code.replace(ENTRY, "function original(")
              + "\nexport function decide(input) {\n  "
              + body
              + "\n}\n");
    }
  }

  static Stream<Arguments> houseBotsAndExcesses() {
    return Arrays.stream(HouseBot.values())
        .flatMap(bot -> Arrays.stream(Excess.values()).map(excess -> Arguments.of(bot, excess)));
  }

  @ParameterizedTest(name = "{0} breaks the {1} limit")
  @MethodSource("houseBotsAndExcesses")
  void losesEveryTurnAndPaysTheFee(HouseBot bot, Excess excess) {
    var port =
        new RunnerDecisionPort(workspace.botRunnerHost(), bots(excess.of(bot), bot.source()));

    var log = Matches.play(port, 2);

    var failed = new EventPayload.DecisionFailed(new BotId(1), DecisionFailure.LIMIT_EXCEEDED);
    assertEquals(
        Collections.nCopies(3, failed), Matches.payloads(log, EventPayload.DecisionFailed.class));
    assertEquals(List.of(), Matches.pricesOf(log, 1));
    assertEquals(
        3,
        Matches.payloads(log, EventPayload.ThinkingFeeCharged.class).stream()
            .filter(charged -> charged.bot().equals(new BotId(1)))
            .count());
    assertEquals(1, Matches.payloads(log, EventPayload.MatchEnded.class).size());
  }
}
