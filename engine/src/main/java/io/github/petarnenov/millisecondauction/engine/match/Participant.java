package io.github.petarnenov.millisecondauction.engine.match;

import io.github.petarnenov.millisecondauction.engine.auction.AuctionResult;
import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.job.OpenJob;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Predicate;

final class Participant {
  private final BotId id;
  private final Map<JobId, OpenJob> openJobs = new LinkedHashMap<>();
  private long credits;

  Participant(BotId id, long startingCredits) {
    this.id = id;
    this.credits = startingCredits;
  }

  BotId id() {
    return id;
  }

  long credits() {
    return credits;
  }

  boolean isBankrupt() {
    return credits == 0;
  }

  void receive(Job job) {
    openJobs.put(job.id(), OpenJob.of(job));
  }

  BotView view(int round, int cores, OptionalLong lastClearingPrice) {
    return new BotView(
        id, round, credits, cores, List.copyOf(openJobs.values()), lastClearingPrice);
  }

  Submission submit(Decision decision, ThinkingFeeRate rate) {
    long fee = rate.feeFor(decision.executedInstructions());
    return switch (decision) {
      case Decision.Bids(var bids, var _) when accepts(bids) ->
          new Submission(seal(bids), Optional.empty(), fee);
      case Decision.Bids _ -> Submission.failed(DecisionFailure.INVALID_OUTPUT, fee);
      case Decision.Failed failed -> Submission.failed(failed.reason(), fee);
    };
  }

  BotRoundResult settle(int round, AuctionResult auction, Submission submission) {
    long payment = buySlices(auction);
    List<JobId> completed = completeFinishedJobs();
    List<JobId> missed = dropExpiredJobs(round);
    long fee = payThinkingFee(submission.thinkingFee());
    return new BotRoundResult(
        id, submission.failure(), completed, missed, payment, fee, credits, isBankrupt());
  }

  private boolean accepts(List<Bid> bids) {
    Map<JobId, Integer> slices = new HashMap<>();
    long unspent = credits;
    for (Bid bid : bids) {
      OpenJob job = openJobs.get(bid.job());
      if (job == null || bid.price() < 0 || bid.price() > unspent) {
        return false;
      }
      if (slices.merge(bid.job(), 1, Integer::sum) > job.remaining()) {
        return false;
      }
      unspent -= bid.price();
    }
    return true;
  }

  private List<SealedBid> seal(List<Bid> bids) {
    return bids.stream().map(bid -> new SealedBid(id, bid.job(), bid.price())).toList();
  }

  private long buySlices(AuctionResult auction) {
    long payment = 0;
    for (SealedBid bid : auction.won()) {
      if (bid.bot().equals(id)) {
        openJobs.computeIfPresent(bid.job(), (_, job) -> job.advance(1));
        payment += auction.clearingPrice();
      }
    }
    credits -= payment;
    return payment;
  }

  private List<JobId> completeFinishedJobs() {
    List<OpenJob> finished = removeJobs(OpenJob::isFinished);
    for (OpenJob job : finished) {
      credits = Math.addExact(credits, job.job().reward());
    }
    return idsOf(finished);
  }

  private List<JobId> dropExpiredJobs(int round) {
    return idsOf(removeJobs(job -> job.job().deadline() <= round));
  }

  private List<OpenJob> removeJobs(Predicate<OpenJob> condition) {
    List<OpenJob> removed = new ArrayList<>(openJobs.values());
    removed.removeIf(condition.negate());
    openJobs.values().removeIf(condition);
    return removed;
  }

  private static List<JobId> idsOf(List<OpenJob> jobs) {
    return jobs.stream().map(job -> job.job().id()).toList();
  }

  private long payThinkingFee(long due) {
    long taken = Math.min(due, credits);
    credits -= taken;
    return taken;
  }

  record Submission(List<SealedBid> bids, Optional<DecisionFailure> failure, long thinkingFee) {
    static Submission failed(DecisionFailure reason, long thinkingFee) {
      return new Submission(List.of(), Optional.of(reason), thinkingFee);
    }
  }
}
