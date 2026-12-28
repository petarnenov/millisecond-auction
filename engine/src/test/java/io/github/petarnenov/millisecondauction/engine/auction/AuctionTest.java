package io.github.petarnenov.millisecondauction.engine.auction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class AuctionTest {
  private static final long SEED = 7;

  private static SealedBid bid(int bot, long price) {
    return bid(bot, 1, price);
  }

  private static SealedBid bid(int bot, int job, long price) {
    return new SealedBid(new BotId(bot), new JobId(job), price);
  }

  private static AuctionResult clear(int cores, long reserve, long seed, SealedBid... bids) {
    return new Auction(cores, reserve).clear(List.of(bids), new Random(seed));
  }

  @Test
  void theHighestBidsWinAndEachWinnerPaysTheHighestLosingBid() {
    var result = clear(2, 1, SEED, bid(3, 4), bid(1, 9), bid(4, 2), bid(2, 7));

    assertEquals(
        new AuctionResult(4, List.of(bid(1, 9), bid(2, 7)), List.of(bid(3, 4), bid(4, 2))), result);
  }

  @Test
  void chargesTheReservePriceWhenNothingLost() {
    var result = clear(2, 3, SEED, bid(1, 9), bid(2, 7));

    assertEquals(new AuctionResult(3, List.of(bid(1, 9), bid(2, 7)), List.of()), result);
  }

  @Test
  void clearsAtTheReservePriceWithoutABid() {
    assertEquals(new AuctionResult(3, List.of(), List.of()), clear(2, 3, SEED));
  }

  @Test
  void aBidBelowTheReserveLosesAndDoesNotSetThePrice() {
    var result = clear(2, 5, SEED, bid(1, 9), bid(2, 3));

    assertEquals(new AuctionResult(5, List.of(bid(1, 9)), List.of(bid(2, 3))), result);
  }

  @Test
  void aBidEqualToTheReserveWins() {
    var result = clear(1, 5, SEED, bid(1, 5));

    assertEquals(new AuctionResult(5, List.of(bid(1, 5)), List.of()), result);
  }

  @Test
  void fewerBidsThanCoresAllWin() {
    var result = clear(4, 1, SEED, bid(1, 9));

    assertEquals(new AuctionResult(1, List.of(bid(1, 9)), List.of()), result);
  }

  static LongStream seeds() {
    return LongStream.rangeClosed(1, 20);
  }

  @ParameterizedTest
  @MethodSource("seeds")
  void aHigherPriceAlwaysBeatsTheDraw(long seed) {
    var result = clear(1, 1, seed, bid(1, 5), bid(2, 6), bid(3, 5));

    assertEquals(List.of(bid(2, 6)), result.won());
  }

  @ParameterizedTest
  @MethodSource("seeds")
  void aTieAtTheLastCoreSetsThePriceToTheTiedBid(long seed) {
    var result = clear(2, 1, seed, bid(1, 9), bid(2, 5), bid(3, 5));

    assertEquals(5, result.clearingPrice());
    assertEquals(2, result.won().size());
    assertEquals(1, result.lost().size());
  }

  @Test
  void theSameSeedGivesTheSameResultForEverySubmissionOrder() {
    var bids = List.of(bid(1, 5), bid(2, 5), bid(2, 2, 5), bid(3, 5));
    var expected = new Auction(2, 1).clear(bids, new Random(SEED));

    for (var order : permutations(bids)) {
      assertEquals(expected, new Auction(2, 1).clear(order, new Random(SEED)), order::toString);
    }
  }

  private static List<List<SealedBid>> permutations(List<SealedBid> bids) {
    if (bids.isEmpty()) {
      return List.of(List.of());
    }
    var orders = new ArrayList<List<SealedBid>>();
    for (var first : bids) {
      var rest = new ArrayList<>(bids);
      rest.remove(first);
      for (var tail : permutations(rest)) {
        var order = new ArrayList<SealedBid>();
        order.add(first);
        order.addAll(tail);
        orders.add(order);
      }
    }
    return orders;
  }

  @Test
  void differentSeedsGiveDifferentWinnersOfATie() {
    var winners =
        seeds()
            .mapToObj(seed -> clear(1, 1, seed, bid(1, 5), bid(2, 5), bid(3, 5)))
            .map(result -> result.won().getFirst().bot().number())
            .collect(Collectors.toSet());

    assertEquals(java.util.Set.of(1, 2, 3), winners);
  }

  @Test
  void pinsTheTieOrderOfOneSeed() {
    var result =
        clear(2, 1, SEED, bid(2, 5), bid(1, 2, 5), bid(3, 9), bid(1, 5), bid(4, 5), bid(2, 2));

    assertEquals(
        new AuctionResult(
            5,
            List.of(bid(3, 9), bid(2, 5)),
            List.of(bid(1, 5), bid(1, 2, 5), bid(4, 5), bid(2, 2))),
        result);
  }

  @ParameterizedTest
  @CsvSource({"0, 1", "1, -1"})
  void rejectsAnAuctionWithoutCoresOrWithANegativeReserve(int cores, long reserve) {
    assertThrows(IllegalArgumentException.class, () -> new Auction(cores, reserve));
  }
}
