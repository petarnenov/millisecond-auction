package io.github.petarnenov.millisecondauction.engine.match;

import io.github.petarnenov.millisecondauction.engine.auction.AuctionResult;
import java.util.List;

/** The bots are those active in the round, in seat order. */
public record RoundResult(int round, AuctionResult auction, List<BotRoundResult> bots) {
  public RoundResult {
    bots = List.copyOf(bots);
  }
}
