package io.github.petarnenov.millisecondauction.engine.match;

import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.FIRST_JOB;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.bids;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.idle;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.match;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.of;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.oneJob;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.port;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.seats;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.thinking;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.thinkingBids;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/** Payments, budgets, deadlines, thinking fee and failed decisions. */
class MatchRoundTest {
  @Test
  void winnersEachPayTheHighestLosingBidAndLosersPayNothing() {
    var match = match().bots(4).cores(2).start();

    var result = match.playRound(seats(bids(9), bids(7), bids(4), bids(2)));

    assertEquals(4, result.auction().clearingPrice());
    assertEquals(
        List.of(4L, 4L, 0L, 0L), result.bots().stream().map(BotRoundResult::payment).toList());
    assertEquals(
        List.of(96L, 96L, 100L, 100L),
        result.bots().stream().map(BotRoundResult::credits).toList());
  }

  @Test
  void eachWonSliceIsPaidFor() {
    var match = match().cores(2).jobs(oneJob(3, 5, 10)).start();

    var result = match.playRound(seats(bids(9, 9), bids(4)));

    assertEquals(8, of(result, 1).payment());
    assertEquals(92, of(result, 1).credits());
  }

  @Test
  void acceptsATotalEqualToTheCredits() {
    var match = match().cores(2).start();

    var result = match.playRound(seats(bids(50, 50), idle()));

    assertEquals(Optional.empty(), of(result, 1).failure());
    assertEquals(2, result.auction().won().size());
  }

  static Stream<Named<Decision>> invalidOutput() {
    var valid = new Bid(FIRST_JOB, 10);
    return Stream.of(
        Named.of("total one above the credits", bids(50, 51)),
        Named.of("negative price", bids(10, -1)),
        Named.of("foreign job", bids(valid, new Bid(new JobId(99), 1))),
        Named.of("more bids than remaining slices", bids(1, 1, 1)),
        Named.of("prices beyond a long total", bids(Long.MAX_VALUE, Long.MAX_VALUE)));
  }

  @ParameterizedTest
  @MethodSource("invalidOutput")
  void invalidOutputDropsAllBidsAndStillChargesTheFee(Decision invalid) {
    var match = match().cores(4).fee(1, 1).start();
    var answer = new Decision.Bids(((Decision.Bids) invalid).bids(), 5);

    var result = match.playRound(seats(answer, bids(3)));

    var rejected = of(result, 1);
    assertEquals(Optional.of(DecisionFailure.INVALID_OUTPUT), rejected.failure());
    assertEquals(0, rejected.payment());
    assertEquals(5, rejected.thinkingFee());
    assertEquals(95, rejected.credits());
    assertEquals(
        List.of(2), result.auction().won().stream().map(bid -> bid.bot().number()).toList());
    assertEquals(List.of(), result.auction().lost());
  }

  @Test
  void rejectsMoreBidsThanTheSlicesStillOpen() {
    var match = match().start();
    var port = port(view -> view.bot().number() == 2 ? idle() : slicesBid(view.round()));

    match.playRound(port);
    var second = match.playRound(port);

    assertEquals(Optional.of(DecisionFailure.INVALID_OUTPUT), of(second, 1).failure());
  }

  private static Decision slicesBid(int round) {
    return round == 1 ? bids(5) : bids(5, 5);
  }

  @Test
  void rejectsABidOnAJobPastItsDeadline() {
    var match = match().jobs(oneJob(2, 0, 10)).start();
    var port = port(view -> view.round() == 3 && view.bot().number() == 1 ? bids(5) : idle());

    match.playRound(port);
    match.playRound(port);
    var third = match.playRound(port);

    assertEquals(Optional.of(DecisionFailure.INVALID_OUTPUT), of(third, 1).failure());
  }

  @ParameterizedTest
  @EnumSource(DecisionFailure.class)
  void aFailedDecisionMeansNoBidPlusTheFeeAndTheMatchGoesOn(DecisionFailure reason) {
    var match = match().fee(1, 1).start();
    var port = seats(new Decision.Failed(reason, 5), bids(3));

    var first = match.playRound(port);
    var second = match.playRound(port);

    var failed = of(first, 1);
    assertEquals(Optional.of(reason), failed.failure());
    assertEquals(0, failed.payment());
    assertEquals(95, failed.credits());
    assertEquals(90, of(second, 1).credits());
  }

  private static Job firstJobDueInRound(int deadline) {
    return new Job(FIRST_JOB, 2, deadline, 20);
  }

  @Test
  void aJobFinishedInItsDeadlineRoundPaysItsReward() {
    var match = match().jobs(oneJob(2, 0, 10)).start();
    var port = seats(bids(5), idle());

    var first = match.playRound(port);
    var second = match.playRound(port);

    assertEquals(List.of(), of(first, 1).completedJobs());
    assertEquals(List.of(firstJobDueInRound(2)), of(second, 1).completedJobs());
    assertEquals(List.of(), of(second, 1).missedJobs());
    assertEquals(100 - 1 - 1 + 20, of(second, 1).credits());
  }

  @Test
  void aJobUnfinishedAfterItsDeadlinePaysNothingAndDisappears() {
    var match = match().jobs(oneJob(2, 0, 10)).start();
    var port = port(view -> view.round() == 1 && view.bot().number() == 1 ? bids(5) : idle());

    match.playRound(port);
    var deadline = match.playRound(port);
    match.playRound(port);

    assertEquals(List.of(), of(deadline, 1).completedJobs());
    assertEquals(List.of(firstJobDueInRound(2)), of(deadline, 1).missedJobs());
    assertEquals(99, of(deadline, 1).credits());
    assertEquals(List.of(), port.view(3, 1).jobs());
  }

  @Test
  void severalSlicesWonInOneRoundAdvanceTheJob() {
    var match = match().cores(2).jobs(oneJob(3, 5, 10)).start();
    var port = port(view -> view.round() == 1 && view.bot().number() == 1 ? bids(5, 5) : idle());

    match.playRound(port);
    match.playRound(port);

    assertEquals(1, port.view(2, 1).jobs().getFirst().remaining());
  }

  @Test
  void aFinishedJobPaysOnceAndLeavesTheView() {
    var match = match().cores(2).start();
    var port = port(view -> view.round() == 1 && view.bot().number() == 1 ? bids(5, 5) : idle());

    var first = match.playRound(port);
    var second = match.playRound(port);

    assertEquals(List.of(firstJobDueInRound(7)), of(first, 1).completedJobs());
    assertEquals(List.of(), of(second, 1).completedJobs());
    assertEquals(List.of(), port.view(2, 1).jobs());
  }

  @Test
  void theConfiguredRateDecidesTheFeeOfTheSameInstructions() {
    var cheap = match().fee(1, 100).start();
    var dear = match().fee(3, 100).start();

    assertEquals(10, of(cheap.playRound(seats(thinking(1_000), idle())), 1).thinkingFee());
    assertEquals(30, of(dear.playRound(seats(thinking(1_000), idle())), 1).thinkingFee());
  }

  @Test
  void theFeeTakesAtMostTheCreditsLeft() {
    var match = match().credits(10).fee(1, 1).start();

    var result = match.playRound(seats(thinking(25), idle()));

    var bot = of(result, 1);
    assertEquals(10, bot.thinkingFee());
    assertEquals(0, bot.credits());
    assertEquals(true, bot.bankrupt());
  }

  @Test
  void theRewardArrivesBeforeTheFeeIsTaken() {
    var match = match().credits(10).reserve(10).fee(1, 1).jobs(oneJob(1, 0, 5)).start();

    var result = match.playRound(seats(thinkingBids(3, 10), idle()));

    var bot = of(result, 1);
    assertEquals(10, bot.payment());
    assertEquals(3, bot.thinkingFee());
    assertEquals(2, bot.credits());
    assertEquals(false, bot.bankrupt());
  }

  @Test
  void aBalanceBeyondALongFails() {
    var match = match().credits(Long.MAX_VALUE).reserve(0).jobs(oneJob(1, 0, 10)).start();
    var port = seats(bids(1), idle());

    assertThrows(ArithmeticException.class, () -> match.playRound(port));
  }
}
