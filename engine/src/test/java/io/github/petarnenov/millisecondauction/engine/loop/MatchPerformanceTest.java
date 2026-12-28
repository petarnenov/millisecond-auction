package io.github.petarnenov.millisecondauction.engine.loop;

import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.match;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.port;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import java.time.Duration;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("performance")
class MatchPerformanceTest {
  private static final Duration LIMIT = Duration.ofSeconds(2);
  private static final long SEED = 42;

  @Test
  void resolvesAndSerializesADefaultMatchWithinTheLimit() {
    var jobs =
        new JobStreamSettings(1, new IntRange(1, 4), new IntRange(0, 6), new IntRange(5, 20));
    var configuration =
        match()
            .bots(8)
            .cores(4)
            .rounds(500)
            .credits(1_000_000)
            .fee(1, 1_000)
            .jobs(jobs)
            .seed(SEED)
            .configuration();
    var loop = new MatchLoop(port(MatchPerformanceTest::bidOnEveryOpenJob));
    var serializer = new EventLogSerializer();

    long start = System.nanoTime();
    var log = loop.play(new MatchId(new UUID(0, 1)), configuration);
    var bytes = serializer.serialize(log);
    var elapsed = Duration.ofNanos(System.nanoTime() - start);

    System.out.printf(
        "Default match resolved and serialized in %d ms: %d events, %d bytes%n",
        elapsed.toMillis(), log.events().size(), bytes.length);
    assertEquals(MatchFormat.DEFAULT, configuration.format());
    assertEveryBotBidsInEveryRound(log);
    assertTrue(elapsed.compareTo(LIMIT) < 0, () -> "took " + elapsed.toMillis() + " ms");
  }

  private static Decision bidOnEveryOpenJob(BotView view) {
    var bids = view.jobs().stream().map(job -> new Bid(job.job().id(), 1)).toList();
    return new Decision.Bids(bids, 1_000);
  }

  private static void assertEveryBotBidsInEveryRound(EventLog log) {
    var biddersByRound =
        log.events().stream()
            .filter(event -> event.payload() instanceof EventPayload.BidSubmitted)
            .collect(
                Collectors.groupingBy(
                    MatchEvent::round,
                    Collectors.mapping(
                        event -> ((EventPayload.BidSubmitted) event.payload()).bid().bot(),
                        Collectors.toSet())));
    assertEquals(500, biddersByRound.size());
    assertTrue(biddersByRound.values().stream().allMatch(bidders -> bidders.size() == 8));
  }
}
