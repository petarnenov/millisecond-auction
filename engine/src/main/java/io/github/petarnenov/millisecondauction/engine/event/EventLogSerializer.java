package io.github.petarnenov.millisecondauction.engine.event;

import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

/** Writes a log as JSON Lines in UTF-8 with a fixed key order: equal logs give equal bytes. */
public final class EventLogSerializer {
  public byte[] serialize(EventLog log) {
    return log.events().stream()
        .map(event -> line(event) + "\n")
        .collect(Collectors.joining())
        .getBytes(StandardCharsets.UTF_8);
  }

  /** The line of one event as it stands in the log, without its line end. */
  public String line(MatchEvent event) {
    JsonLine line =
        new JsonLine()
            .text("match", event.match().value().toString())
            .number("sequence", event.sequence())
            .number("round", event.round())
            .text("type", event.payload().type().name());
    return withFields(line, event.payload()).end();
  }

  private static JsonLine withFields(JsonLine line, EventPayload payload) {
    return switch (payload) {
      case EventPayload.MatchStarted started -> matchStarted(line, started);
      case EventPayload.JobArrived(var job) -> jobArrived(line, job);
      case EventPayload.BidSubmitted(var bid) -> bid(line, bid);
      case EventPayload.DecisionFailed(var bot, var reason) ->
          bot(line, bot).text("reason", reason.name());
      case EventPayload.ClearingPriceSet(var price) -> line.number("price", price);
      case EventPayload.BidWon(var bid, var paid) -> bid(line, bid).number("paid", paid);
      case EventPayload.BidLost(var bid) -> bid(line, bid);
      case EventPayload.JobCompleted(var bot, var job, var reward) ->
          botJob(line, bot, job).number("reward", reward);
      case EventPayload.DeadlineMissed(var bot, var job) -> botJob(line, bot, job);
      case EventPayload.ThinkingFeeCharged(var bot, var fee) -> bot(line, bot).number("fee", fee);
      case EventPayload.BotBankrupt(var bot) -> bot(line, bot);
      case EventPayload.MatchEnded(var winners) ->
          line.numbers("winners", winners.stream().mapToInt(BotId::number));
    };
  }

  private static JsonLine matchStarted(JsonLine line, EventPayload.MatchStarted started) {
    MatchFormat format = started.format();
    return line.number("engineVersion", started.engineVersion().number())
        .number("bots", format.bots())
        .number("cores", format.cores())
        .number("rounds", format.rounds())
        .number("virtualMillisPerSlice", format.virtualMillisPerSlice())
        .number("startingCredits", started.startingCredits())
        .number("reservePrice", started.reservePrice());
  }

  private static JsonLine jobArrived(JsonLine line, Job job) {
    return line.number("job", job.id().number())
        .number("size", job.size())
        .number("deadline", job.deadline())
        .number("reward", job.reward());
  }

  private static JsonLine bot(JsonLine line, BotId bot) {
    return line.number("bot", bot.number());
  }

  private static JsonLine botJob(JsonLine line, BotId bot, JobId job) {
    return bot(line, bot).number("job", job.number());
  }

  private static JsonLine bid(JsonLine line, SealedBid bid) {
    return botJob(line, bid.bot(), bid.job()).number("price", bid.price());
  }
}
