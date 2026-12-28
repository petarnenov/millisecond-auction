package io.github.petarnenov.millisecondauction.engine.match;

import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.SEED;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.bids;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.idle;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.match;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.port;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.seat;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.seats;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.thinking;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.engine.auction.AuctionResult;
import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobStream;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.job.OpenJob;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Views, bankruptcy, winners, the decision port and repeatability. */
class MatchLifecycleTest {
  private static final JobStreamSettings VARIED_JOBS =
      new JobStreamSettings(1, new IntRange(1, 4), new IntRange(0, 6), new IntRange(5, 20));

  @Test
  void everyBotReceivesTheSeededJobsOfTheMatch() {
    var slack = new IntRange(10, 10);
    var settings = new JobStreamSettings(1, new IntRange(1, 4), slack, new IntRange(5, 20));
    var match = match().bots(3).rounds(5).jobs(settings).start();
    var port = port(view -> idle());

    IntStream.rangeClosed(1, 5).forEach(round -> match.playRound(port));

    var stream = JobStream.draw(settings, 5, new Random(SEED));
    var arrived = new ArrayList<Job>();
    for (int round = 1; round <= 5; round++) {
      arrived.add(stream.arrivingIn(round).orElseThrow());
      for (int bot = 1; bot <= 3; bot++) {
        assertEquals(arrived, port.view(round, bot).jobs().stream().map(OpenJob::job).toList());
      }
    }
  }

  @Test
  void theConfiguredSeedDecidesTheJobs() {
    long otherSeed = 7;
    var match = match().seed(otherSeed).jobs(VARIED_JOBS).start();
    var port = port(view -> idle());

    match.playRound(port);

    var configured = firstJob(otherSeed);
    assertNotEquals(firstJob(SEED), configured);
    assertEquals(configured, port.view(1, 1).jobs().getFirst().job());
  }

  private static Job firstJob(long seed) {
    return JobStream.draw(VARIED_JOBS, 1, new Random(seed)).arrivingIn(1).orElseThrow();
  }

  @Test
  void aViewHoldsOnlyTheOwnCreditsAndProgress() {
    var match = match().cores(1).start();
    var port = seats(bids(9), bids(4));

    match.playRound(port);
    match.playRound(port);

    var winner = port.view(2, 1);
    var loser = port.view(2, 2);
    assertEquals(96, winner.credits());
    assertEquals(1, winner.jobs().getFirst().remaining());
    assertEquals(100, loser.credits());
    assertEquals(2, loser.jobs().getFirst().remaining());
    assertEquals(1, winner.cores());
    assertEquals(2, winner.round());
  }

  @Test
  void theViewCarriesTheLastClearingPriceFromTheSecondRoundOn() {
    var match = match().reserve(2).start();
    var port = port(view -> view.round() == 1 ? bids(view.bot().number() == 1 ? 9 : 4) : idle());

    match.playRound(port);
    match.playRound(port);
    match.playRound(port);

    assertEquals(OptionalLong.empty(), port.view(1, 1).lastClearingPrice());
    assertEquals(OptionalLong.of(4), port.view(2, 1).lastClearingPrice());
    assertEquals(OptionalLong.of(2), port.view(3, 1).lastClearingPrice());
  }

  @Test
  void aBankruptBotLeaves() {
    var match = match().bots(3).credits(10).fee(1, 1).start();
    var port = seats(idle(), thinking(10), idle());

    var first = match.playRound(port);
    var second = match.playRound(port);

    assertTrue(MatchFixture.of(first, 2).bankrupt());
    assertEquals(
        List.of(seat(1), seat(3)),
        port.calls.get(1).stream()
            .map(BotView::bot)
            .sorted(java.util.Comparator.comparingInt(BotId::number))
            .toList());
    assertEquals(
        List.of(seat(1), seat(3)), second.bots().stream().map(BotRoundResult::bot).toList());
  }

  @Test
  void roundsGoOnWithoutThePortOnceEveryBotIsBankrupt() {
    var match = match().credits(10).reserve(3).fee(1, 1).start();
    var port = seats(thinking(10), thinking(10));

    match.playRound(port);
    var second = match.playRound(port);
    var third = match.playRound(port);

    var empty = new AuctionResult(3, List.of(), List.of());
    assertEquals(new RoundResult(2, empty, List.of()), second);
    assertEquals(new RoundResult(3, empty, List.of()), third);
    assertEquals(1, port.calls.size());
    assertTrue(match.isFinished());
    assertEquals(Set.of(), match.winners());
  }

  @Test
  void theBotWithTheMostCreditsWins() {
    var match = match().rounds(1).start();

    match.playRound(seats(bids(5), idle()));

    assertEquals(Set.of(seat(2)), match.winners());
  }

  @Test
  void botsWithEqualMostCreditsWinTogether() {
    var match = match().bots(3).rounds(1).fee(1, 1).start();

    match.playRound(seats(idle(), thinking(1), idle()));

    assertEquals(Set.of(seat(1), seat(3)), match.winners());
  }

  @Test
  void isFinishedOnlyAfterTheLastRound() {
    var match = match().rounds(2).start();
    var port = seats(idle(), idle());

    match.playRound(port);
    assertFalse(match.isFinished());
    assertThrows(IllegalStateException.class, match::winners);
    match.playRound(port);

    assertTrue(match.isFinished());
    assertThrows(IllegalStateException.class, () -> match.playRound(port));
  }

  @Test
  void rejectsAMissingAnswer() {
    var match = match().start();
    DecisionPort silent = views -> Map.of(seat(1), idle());

    assertThrows(IllegalArgumentException.class, () -> match.playRound(silent));
  }

  @Test
  void theSameConfigurationAndAnswersGiveEqualRoundsInAnyAnswerOrder() {
    var inOrder = playTiedMatch(port(MatchLifecycleTest::tiedBid));
    var repeated = playTiedMatch(port(MatchLifecycleTest::tiedBid));
    var reversed = playTiedMatch(MatchLifecycleTest::answerInReverse);

    assertTrue(inOrder.stream().anyMatch(round -> !round.auction().lost().isEmpty()));
    assertEquals(inOrder, repeated);
    assertEquals(inOrder, reversed);
  }

  private static List<RoundResult> playTiedMatch(DecisionPort port) {
    var match = match().bots(4).cores(2).rounds(40).fee(1, 10).jobs(VARIED_JOBS).start();
    return IntStream.rangeClosed(1, 40).mapToObj(round -> match.playRound(port)).toList();
  }

  private static Decision tiedBid(BotView view) {
    long instructions = 7L * view.bot().number() + view.round();
    var bids =
        view.jobs().stream()
            .limit(1)
            .filter(job -> view.credits() >= 3)
            .map(job -> new Bid(job.job().id(), 3))
            .toList();
    return new Decision.Bids(bids, instructions);
  }

  private static Map<BotId, Decision> answerInReverse(List<BotView> views) {
    var answers = new LinkedHashMap<BotId, Decision>();
    views.reversed().forEach(view -> answers.put(view.bot(), tiedBid(view)));
    return answers;
  }
}
