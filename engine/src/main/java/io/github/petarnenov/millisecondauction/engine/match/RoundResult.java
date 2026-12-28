package io.github.petarnenov.millisecondauction.engine.match;

import io.github.petarnenov.millisecondauction.engine.auction.AuctionResult;
import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import java.util.List;
import java.util.Optional;

/**
 * The bots are those active in the round, in seat order. The submitted bids are the accepted ones,
 * in seat order and then in the order the bot gave them.
 */
public record RoundResult(
    int round,
    Optional<Job> arrivedJob,
    List<SealedBid> submitted,
    AuctionResult auction,
    List<BotRoundResult> bots) {
  public RoundResult {
    submitted = List.copyOf(submitted);
    bots = List.copyOf(bots);
  }
}
