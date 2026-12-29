package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.job.OpenJob;
import io.github.petarnenov.millisecondauction.engine.loop.MatchLoop;
import io.github.petarnenov.millisecondauction.engine.match.Economy;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

/** Short matches with a new job every round, and single rounds for the port. */
public final class Matches {

  private static final int ROUNDS = 3;

  private Matches() {}

  public static EventLog play(DecisionPort port, int bots) {
    var configuration =
        new MatchConfiguration(
            new MatchFormat(bots, 8, ROUNDS, 10),
            new Economy(10_000, 1, new ThinkingFeeRate(1, 1_000)),
            new JobStreamSettings(
                1, new IntRange(50, 50), new IntRange(10, 10), new IntRange(5, 5)),
            20261228L);
    return new MatchLoop(port).play(new MatchId(new UUID(5, 5)), configuration);
  }

  public static <T extends EventPayload> List<T> payloads(EventLog log, Class<T> type) {
    return log.events().stream()
        .map(MatchEvent::payload)
        .filter(type::isInstance)
        .map(type::cast)
        .toList();
  }

  static List<Long> pricesOf(EventLog log, int bot) {
    return payloads(log, EventPayload.BidSubmitted.class).stream()
        .filter(submitted -> submitted.bid().bot().equals(new BotId(bot)))
        .map(submitted -> submitted.bid().price())
        .toList();
  }

  public static byte[] serialized(EventLog log) {
    return new EventLogSerializer().serialize(log);
  }

  /** What bot 1 sees in the first round, with one open job. */
  static BotView view() {
    return view(100, 50, OptionalLong.empty());
  }

  static BotView view(long credits, long reward, OptionalLong lastClearingPrice) {
    var job = OpenJob.of(new Job(new JobId(1), 1, 5, reward));
    return new BotView(new BotId(1), 1, credits, 1, List.of(job), lastClearingPrice);
  }
}
