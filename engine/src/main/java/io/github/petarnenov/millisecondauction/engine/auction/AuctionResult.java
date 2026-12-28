package io.github.petarnenov.millisecondauction.engine.auction;

import java.util.List;

/** Both lists are in rank order. */
public record AuctionResult(long clearingPrice, List<SealedBid> won, List<SealedBid> lost) {
  public AuctionResult {
    won = List.copyOf(won);
    lost = List.copyOf(lost);
  }
}
