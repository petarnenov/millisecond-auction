package io.github.petarnenov.millisecondauction.engine.loop;

import io.github.petarnenov.millisecondauction.engine.auction.AuctionResult;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EngineVersion;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.match.BotRoundResult;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.RoundResult;
import java.util.ArrayList;
import java.util.List;

/** Numbers the events of one match in the order in which they are recorded. */
final class MatchRecorder {
  private final MatchId match;
  private final MatchObserver observer;
  private final List<MatchEvent> events = new ArrayList<>();
  private int round;

  MatchRecorder(MatchId match, MatchObserver observer) {
    this.match = match;
    this.observer = observer;
  }

  void start(MatchConfiguration configuration) {
    add(
        new EventPayload.MatchStarted(
            EngineVersion.CURRENT,
            configuration.format(),
            configuration.economy().startingCredits(),
            configuration.economy().reservePrice()));
  }

  void record(RoundResult result) {
    round = result.round();
    result.arrivedJob().ifPresent(job -> add(new EventPayload.JobArrived(job)));
    result.submitted().forEach(bid -> add(new EventPayload.BidSubmitted(bid)));
    result.bots().forEach(this::recordFailure);
    recordAuction(result.auction());
    result.bots().forEach(this::recordSettlement);
  }

  void end(List<BotId> winners) {
    add(new EventPayload.MatchEnded(winners));
  }

  EventLog log() {
    return new EventLog(match, events);
  }

  private void recordFailure(BotRoundResult bot) {
    bot.failure().ifPresent(reason -> add(new EventPayload.DecisionFailed(bot.bot(), reason)));
  }

  private void recordAuction(AuctionResult auction) {
    long price = auction.clearingPrice();
    add(new EventPayload.ClearingPriceSet(price));
    auction.won().forEach(bid -> add(new EventPayload.BidWon(bid, price)));
    auction.lost().forEach(bid -> add(new EventPayload.BidLost(bid)));
  }

  private void recordSettlement(BotRoundResult result) {
    BotId bot = result.bot();
    result
        .completedJobs()
        .forEach(job -> add(new EventPayload.JobCompleted(bot, job.id(), job.reward())));
    result.missedJobs().forEach(job -> add(new EventPayload.DeadlineMissed(bot, job.id())));
    if (result.thinkingFee() > 0) {
      add(new EventPayload.ThinkingFeeCharged(bot, result.thinkingFee()));
    }
    if (result.bankrupt()) {
      add(new EventPayload.BotBankrupt(bot));
    }
  }

  private void add(EventPayload payload) {
    MatchEvent event = new MatchEvent(match, events.size() + 1L, round, payload);
    events.add(event);
    observer.recorded(event);
  }
}
