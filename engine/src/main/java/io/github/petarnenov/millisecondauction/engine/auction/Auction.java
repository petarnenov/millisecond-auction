package io.github.petarnenov.millisecondauction.engine.auction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public final class Auction {
  private static final Comparator<SealedBid> CANONICAL_ORDER =
      Comparator.<SealedBid>comparingInt(bid -> bid.bot().number())
          .thenComparingInt(bid -> bid.job().number())
          .thenComparingLong(SealedBid::price);
  private static final Comparator<SealedBid> HIGHEST_PRICE_FIRST =
      Comparator.comparingLong(SealedBid::price).reversed();

  private final int cores;
  private final long reservePrice;

  public Auction(int cores, long reservePrice) {
    if (cores < 1) {
      throw new IllegalArgumentException("An auction needs at least one core");
    }
    if (reservePrice < 0) {
      throw new IllegalArgumentException("A reserve price cannot be negative");
    }
    this.cores = cores;
    this.reservePrice = reservePrice;
  }

  public AuctionResult clear(Collection<SealedBid> bids, Random random) {
    List<SealedBid> ranked = rank(bids, random);
    int awarded = (int) ranked.stream().limit(cores).filter(this::reachesReserve).count();
    List<SealedBid> lost = ranked.subList(awarded, ranked.size());
    return new AuctionResult(clearingPrice(lost), ranked.subList(0, awarded), lost);
  }

  private boolean reachesReserve(SealedBid bid) {
    return bid.price() >= reservePrice;
  }

  private long clearingPrice(List<SealedBid> lost) {
    return lost.isEmpty() ? reservePrice : Math.max(lost.getFirst().price(), reservePrice);
  }

  private static List<SealedBid> rank(Collection<SealedBid> bids, Random random) {
    List<SealedBid> ranked = new ArrayList<>(bids);
    ranked.sort(CANONICAL_ORDER);
    shuffle(ranked, random);
    // The sort is stable, so equal prices keep the drawn order.
    ranked.sort(HIGHEST_PRICE_FIRST);
    return ranked;
  }

  // Collections.shuffle does not specify its draws, so a seed could rank ties differently.
  private static void shuffle(List<SealedBid> bids, Random random) {
    for (int last = bids.size() - 1; last > 0; last--) {
      Collections.swap(bids, last, random.nextInt(last + 1));
    }
  }
}
