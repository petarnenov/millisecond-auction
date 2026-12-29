package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import static io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace.strategy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The strategy the editor starts from. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class SampleStrategyTest {

  @AutoClose private final RunnerWorkspace workspace = new RunnerWorkspace();

  @Test
  void playsAWholeMatchWithoutAFailedDecision() {
    var sample = strategy("sample");

    var log = Duels.play(workspace.botRunnerHost(), new ThinkingFeeRate(1, 50), sample, sample);

    assertEquals(List.of(), Matches.payloads(log, EventPayload.DecisionFailed.class));
    assertFalse(Matches.pricesOf(log, 1).isEmpty(), "the sample never bid");
  }
}
