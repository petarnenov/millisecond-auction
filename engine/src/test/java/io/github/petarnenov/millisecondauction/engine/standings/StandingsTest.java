package io.github.petarnenov.millisecondauction.engine.standings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EngineVersion;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Credits, order and leaders, read from hand-written logs. */
class StandingsTest {
  private static final MatchId MATCH = new MatchId(new UUID(0, 1));
  private static final BotId FIRST = new BotId(1);
  private static final BotId SECOND = new BotId(2);
  private static final BotId THIRD = new BotId(3);
  private static final JobId JOB = new JobId(1);

  @Test
  void everyBotStartsWithTheStartingCreditsInSeatOrder() {
    var standings = Standings.of(log(started(3, 100)));

    assertEquals(
        List.of(solvent(FIRST, 100), solvent(SECOND, 100), solvent(THIRD, 100)), standings.bots());
  }

  @Test
  void paymentsAndFeesAreSpentAndRewardsAreEarned() {
    var standings =
        Standings.of(
            log(
                started(2, 100),
                won(FIRST, 30),
                new EventPayload.JobCompleted(FIRST, JOB, 50),
                new EventPayload.ThinkingFeeCharged(FIRST, 7)));

    assertEquals(List.of(solvent(FIRST, 113), solvent(SECOND, 100)), standings.bots());
  }

  @Test
  void theEventsWithoutAnEffectOnTheCreditsChangeNothing() {
    var bid = new SealedBid(FIRST, JOB, 9);

    var standings =
        Standings.of(
            log(
                started(2, 100),
                new EventPayload.BidSubmitted(bid),
                new EventPayload.BidLost(bid),
                new EventPayload.ClearingPriceSet(9),
                new EventPayload.DeadlineMissed(FIRST, JOB),
                new EventPayload.MatchEnded(List.of(SECOND))));

    assertEquals(List.of(solvent(FIRST, 100), solvent(SECOND, 100)), standings.bots());
  }

  @Test
  void ranksByCreditsAndBySeatWhereTheCreditsAreEqual() {
    var standings = Standings.of(log(started(3, 100), won(FIRST, 1)));

    assertEquals(
        List.of(solvent(SECOND, 100), solvent(THIRD, 100), solvent(FIRST, 99)), standings.bots());
  }

  @Test
  void theBotWithTheMostCreditsLeads() {
    var standings = Standings.of(log(started(2, 100), won(FIRST, 1)));

    assertEquals(List.of(SECOND), standings.leaders());
  }

  @Test
  void botsWithEqualMostCreditsLeadTogetherInSeatOrder() {
    var standings =
        Standings.of(log(started(3, 100), new EventPayload.ThinkingFeeCharged(SECOND, 1)));

    assertEquals(List.of(FIRST, THIRD), standings.leaders());
  }

  @Test
  void aBankruptBotNeverLeads() {
    var standings = Standings.of(log(started(2, 100), won(SECOND, 1), bankrupt(FIRST)));

    assertEquals(List.of(SECOND), standings.leaders());
  }

  @Test
  void nobodyLeadsOnceEveryBotIsBankrupt() {
    var standings =
        Standings.of(
            log(
                started(2, 10),
                new EventPayload.ThinkingFeeCharged(FIRST, 10),
                bankrupt(FIRST),
                new EventPayload.ThinkingFeeCharged(SECOND, 10),
                bankrupt(SECOND)));

    assertEquals(List.of(), standings.leaders());
  }

  @Test
  void noCreditsLeftInTheMiddleOfARoundIsNotBankruptcy() {
    var standings = Standings.of(log(started(2, 4), won(FIRST, 4)));

    assertEquals(List.of(solvent(SECOND, 4), solvent(FIRST, 0)), standings.bots());
  }

  @Test
  void rejectsAnEmptyLog() {
    var empty = log();

    assertThrows(IllegalArgumentException.class, () -> Standings.of(empty));
  }

  @Test
  void rejectsALogThatDoesNotBeginWithTheStartOfTheMatch() {
    var headless = log(new EventPayload.ClearingPriceSet(1), started(2, 100));

    assertThrows(IllegalArgumentException.class, () -> Standings.of(headless));
  }

  @Test
  void rejectsAnEventOfABotWithoutASeat() {
    var foreign = log(started(2, 100), won(THIRD, 1));

    assertThrows(IllegalArgumentException.class, () -> Standings.of(foreign));
  }

  @Test
  void rejectsNegativeCredits() {
    assertThrows(IllegalArgumentException.class, () -> new BotStanding(FIRST, -1, false));
  }

  private static EventPayload started(int bots, long startingCredits) {
    return new EventPayload.MatchStarted(
        EngineVersion.CURRENT, new MatchFormat(bots, 1, 1, 10), startingCredits, 1);
  }

  private static EventPayload won(BotId bot, long paid) {
    return new EventPayload.BidWon(new SealedBid(bot, JOB, paid), paid);
  }

  private static EventPayload bankrupt(BotId bot) {
    return new EventPayload.BotBankrupt(bot);
  }

  private static BotStanding solvent(BotId bot, long credits) {
    return new BotStanding(bot, credits, false);
  }

  private static EventLog log(EventPayload... payloads) {
    var events = new ArrayList<MatchEvent>();
    for (var payload : payloads) {
      events.add(new MatchEvent(MATCH, events.size() + 1L, 1, payload));
    }
    return new EventLog(MATCH, events);
  }
}
