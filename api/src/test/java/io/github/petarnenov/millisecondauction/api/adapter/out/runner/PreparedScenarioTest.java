package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.strategy;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * INTENT §12.7: the quick and simple Greedy against a strategy that plans better and thinks much
 * more. Only the cost of thinking differs between the two matches.
 */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class PreparedScenarioTest {

  private static final int GREEDY = 1;
  private static final int DELIBERATE = 2;

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @ParameterizedTest(name = "at {0}/50 seat {1} wins")
  @CsvSource({"0, " + DELIBERATE, "1, " + GREEDY})
  void letsTheCostOfThinkingDecideTheWinner(long credits, int winner) {
    var log =
        Duels.play(
            workspace.botRunnerHost(),
            new ThinkingFeeRate(credits, 50),
            HouseBot.GREEDY.source(),
            strategy("scenario/deliberate"));

    assertEquals(List.of(), Matches.payloads(log, EventPayload.DecisionFailed.class));
    assertEquals(
        List.of(new EventPayload.MatchEnded(List.of(new BotId(winner)))),
        Matches.payloads(log, EventPayload.MatchEnded.class));
  }
}
