package io.github.petarnenov.millisecondauction.api.application.match;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.event.EngineVersion;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.ArrayList;
import java.util.List;
import java.util.LongSummaryStatistics;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongBiFunction;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PlayHouseMatchTest {

  private static final long SEED = 20261228;

  private final List<Map<BotId, StrategySource>> openedPorts = new ArrayList<>();

  // Every bot bids nothing and reports 101 executed statements, so that the fee rate shows.
  private final DecisionPorts decisionPorts =
      strategies -> {
        openedPorts.add(strategies);
        return views ->
            views.stream()
                .collect(Collectors.toMap(BotView::bot, view -> new Decision.Bids(List.of(), 101)));
      };

  @Test
  void seatsTheHouseBotsOnOnePortInTheirOrder() {
    play();

    assertEquals(
        List.of(
            Map.of(
                new BotId(1), HouseBot.GREEDY.source(),
                new BotId(2), HouseBot.SNIPER.source(),
                new BotId(3), HouseBot.MISER.source(),
                new BotId(4), HouseBot.CHAOS.source(),
                new BotId(5), HouseBot.BROKER.source())),
        openedPorts);
  }

  @Test
  void takesTheMatchIdFromTheSeed() {
    assertEquals(new MatchId(new UUID(0, SEED)), play().match());
  }

  @Test
  void playsTheHouseFormatWithTheStartingCreditsAndReservePrice() {
    var started = payloads(play(), EventPayload.MatchStarted.class);

    assertEquals(
        List.of(
            new EventPayload.MatchStarted(
                EngineVersion.CURRENT, new MatchFormat(5, 4, 500, 10), 1_000, 1)),
        started);
  }

  @Test
  void chargesTheGivenThinkingFeeRate() {
    var fees = payloads(play(), EventPayload.ThinkingFeeCharged.class);

    assertEquals(3, fees.getFirst().fee());
  }

  // The 250 jobs of this seed reach both ends of every range.
  @Test
  void drawsAJobEveryOtherRoundWithinTheHouseRanges() {
    var arrivals =
        play().events().stream()
            .filter(event -> event.payload() instanceof EventPayload.JobArrived)
            .toList();

    assertEquals(250, arrivals.size());
    assertEquals(List.of(1, 3, 5), arrivals.stream().limit(3).map(MatchEvent::round).toList());
    assertRange(2, 6, arrivals, (job, arrival) -> job.size());
    assertRange(2, 8, arrivals, (job, arrival) -> job.deadline() - job.size() + 1 - arrival);
    assertRange(5, 20, arrivals, (job, arrival) -> job.reward() / job.size());
  }

  private EventLog play() {
    return new PlayHouseMatch(decisionPorts).play(SEED, new ThinkingFeeRate(1, 50));
  }

  private static void assertRange(
      long min, long max, List<MatchEvent> arrivals, ToLongBiFunction<Job, Integer> drawn) {
    LongSummaryStatistics values =
        arrivals.stream()
            .mapToLong(event ->
                drawn.applyAsLong(((EventPayload.JobArrived) event.payload()).job(), event.round()))
            .summaryStatistics();
    assertEquals(List.of(min, max), List.of(values.getMin(), values.getMax()));
  }

  private static <T extends EventPayload> List<T> payloads(EventLog log, Class<T> type) {
    return log.events().stream()
        .map(MatchEvent::payload)
        .filter(type::isInstance)
        .map(type::cast)
        .toList();
  }
}
