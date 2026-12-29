package io.github.petarnenov.millisecondauction.engine.loop;

import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.FIRST_JOB;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.SEED;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.bids;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.idle;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.jobsEvery;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.match;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.oneJob;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.port;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.seat;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.seats;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.thinking;
import static io.github.petarnenov.millisecondauction.engine.match.MatchFixture.thinkingBids;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.event.EngineVersion;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.event.EventType;
import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.match.BotRoundResult;
import io.github.petarnenov.millisecondauction.engine.match.Match;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFixture;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.standings.BotStanding;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class MatchLoopTest {
  private static final MatchId MATCH =
      new MatchId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
  private static final MatchId OTHER_MATCH =
      new MatchId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
  private static final JobId SECOND_JOB = new JobId(2);
  private static final long OTHER_SEED = 7;
  // With this seed the first job draws a slack of 1 and the second of 0: both are due in round 2.
  private static final long SEED_OF_A_SHARED_DEADLINE = 3;

  @Test
  void theSameMatchPlayedTwiceGivesEqualBytes() {
    var configuration = busyMatch(SEED).configuration();

    var first = bytes(play(MATCH, configuration, port(MatchLoopTest::busyBot)));
    var second = bytes(play(MATCH, configuration, port(MatchLoopTest::busyBot)));

    assertArrayEquals(first, second);
  }

  @Test
  void theOrderOfTheAnswersDoesNotChangeTheBytes() {
    var configuration = busyMatch(SEED).configuration();

    var inOrder = bytes(play(MATCH, configuration, port(MatchLoopTest::busyBot)));
    var reversed = bytes(play(MATCH, configuration, MatchLoopTest::answerInReverse));

    assertArrayEquals(inOrder, reversed);
  }

  @Test
  void anotherSeedGivesOtherBytes() {
    var first = bytes(play(MATCH, busyMatch(SEED).configuration(), port(MatchLoopTest::busyBot)));
    var other =
        bytes(play(MATCH, busyMatch(OTHER_SEED).configuration(), port(MatchLoopTest::busyBot)));

    assertFalse(Arrays.equals(first, other));
  }

  @Test
  void anotherMatchIdChangesOnlyTheMatchField() {
    var configuration = busyMatch(SEED).configuration();

    var first = bytes(play(MATCH, configuration, port(MatchLoopTest::busyBot)));
    var other = bytes(play(OTHER_MATCH, configuration, port(MatchLoopTest::busyBot)));

    var renamed =
        new String(first, StandardCharsets.UTF_8)
            .replace(matchField(MATCH), matchField(OTHER_MATCH));
    assertArrayEquals(renamed.getBytes(StandardCharsets.UTF_8), other);
  }

  @Test
  void numbersTheEventsFromOneWithoutAGap() {
    var log = play(MATCH, busyMatch(SEED).configuration(), port(MatchLoopTest::busyBot));

    var sequences = log.events().stream().map(MatchEvent::sequence).toList();
    assertEquals(LongStream.rangeClosed(1, sequences.size()).boxed().toList(), sequences);
    assertEquals(500, log.events().getLast().round());
  }

  @Test
  void writesTheGoldenLogOfAMatchWithEveryEventType() {
    var fixture = match().bots(3).rounds(2).credits(10).fee(1, 1).jobs(oneJob(1, 0, 10));
    var port = port(view -> view.round() == 1 ? goldenOpening(view.bot().number()) : idle());

    var log = play(MATCH, fixture.configuration(), port);

    var expected =
        """
        {"match":"00000000-0000-0000-0000-000000000001","sequence":1,"round":0,"type":"MATCH_STARTED","engineVersion":1,"bots":3,"cores":1,"rounds":2,"virtualMillisPerSlice":10,"startingCredits":10,"reservePrice":1}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":2,"round":1,"type":"JOB_ARRIVED","job":1,"size":1,"deadline":1,"reward":10}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":3,"round":1,"type":"BID_SUBMITTED","bot":1,"job":1,"price":5}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":4,"round":1,"type":"BID_SUBMITTED","bot":2,"job":1,"price":3}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":5,"round":1,"type":"DECISION_FAILED","bot":3,"reason":"EXCEPTION"}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":6,"round":1,"type":"CLEARING_PRICE_SET","price":3}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":7,"round":1,"type":"BID_WON","bot":1,"job":1,"price":5,"paid":3}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":8,"round":1,"type":"BID_LOST","bot":2,"job":1,"price":3}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":9,"round":1,"type":"JOB_COMPLETED","bot":1,"job":1,"reward":10}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":10,"round":1,"type":"DEADLINE_MISSED","bot":2,"job":1}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":11,"round":1,"type":"THINKING_FEE_CHARGED","bot":2,"fee":1}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":12,"round":1,"type":"DEADLINE_MISSED","bot":3,"job":1}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":13,"round":1,"type":"THINKING_FEE_CHARGED","bot":3,"fee":10}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":14,"round":1,"type":"BOT_BANKRUPT","bot":3}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":15,"round":2,"type":"CLEARING_PRICE_SET","price":1}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":16,"round":2,"type":"MATCH_ENDED","winners":[1]}
        """;
    assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), bytes(log));
    assertEquals(
        List.of(EventType.values()),
        log.events().stream().map(event -> event.payload().type()).distinct().sorted().toList());
  }

  private static Decision goldenOpening(int bot) {
    return switch (bot) {
      case 1 -> bids(5);
      case 2 -> thinkingBids(1, 3);
      default -> new Decision.Failed(DecisionFailure.EXCEPTION, 10);
    };
  }

  @Test
  void theFirstEventDescribesTheMatchAndTheEngineVersion() {
    var configuration = match().reserve(2).configuration();

    var log = play(MATCH, configuration, seats(idle(), idle()));

    var expected =
        new EventPayload.MatchStarted(EngineVersion.CURRENT, new MatchFormat(2, 1, 3, 10), 100, 2);
    assertEquals(new MatchEvent(MATCH, 1, 0, expected), log.events().getFirst());
  }

  @Test
  void bidsFollowTheSeatsAndResultsFollowTheRanking() {
    var configuration = match().bots(3).cores(2).rounds(1).configuration();

    var log = play(MATCH, configuration, seats(bids(2, 8), bids(5), bids(9)));

    assertEquals(
        List.of(
            new EventPayload.JobArrived(new Job(FIRST_JOB, 2, 7, 20)),
            submitted(1, 2),
            submitted(1, 8),
            submitted(2, 5),
            submitted(3, 9),
            new EventPayload.ClearingPriceSet(5),
            new EventPayload.BidWon(sealed(3, 9), 5),
            new EventPayload.BidWon(sealed(1, 8), 5),
            new EventPayload.BidLost(sealed(2, 5)),
            new EventPayload.BidLost(sealed(1, 2)),
            new EventPayload.MatchEnded(List.of(seat(2)))),
        ofRound(log, 1));
  }

  @Test
  void everyRoundHasAClearingPriceEvenWithoutBids() {
    var configuration = match().reserve(3).jobs(oneJob(1, 5, 10)).configuration();

    var log = play(MATCH, configuration, seats(idle(), idle()));

    var price = new EventPayload.ClearingPriceSet(3);
    assertEquals(List.of(price), ofRound(log, 2));
    assertEquals(
        List.of(price, new EventPayload.MatchEnded(List.of(seat(1), seat(2)))), ofRound(log, 3));
  }

  @Test
  void chargesNoFeeEventForAFeeOfZero() {
    var configuration = match().rounds(1).fee(1, 1).configuration();

    var log = play(MATCH, configuration, seats(idle(), thinking(5)));

    assertEquals(
        List.of(new EventPayload.ThinkingFeeCharged(seat(2), 5)),
        ofType(log, EventType.THINKING_FEE_CHARGED));
  }

  @Test
  void aFailedOrRejectedDecisionHasAnEventAndNoBid() {
    var configuration = match().rounds(1).configuration();
    var failed = new Decision.Failed(DecisionFailure.LIMIT_EXCEEDED, 0);

    var log = play(MATCH, configuration, seats(failed, bids(101)));

    assertEquals(
        List.of(
            new EventPayload.JobArrived(new Job(FIRST_JOB, 2, 7, 20)),
            new EventPayload.DecisionFailed(seat(1), DecisionFailure.LIMIT_EXCEEDED),
            new EventPayload.DecisionFailed(seat(2), DecisionFailure.INVALID_OUTPUT),
            new EventPayload.ClearingPriceSet(1),
            new EventPayload.MatchEnded(List.of(seat(1), seat(2)))),
        ofRound(log, 1));
  }

  @Test
  void jobsCompletedTogetherAppearInArrivalOrder() {
    var configuration = match().cores(2).rounds(2).jobs(jobsEvery(1, 1, 5, 10)).configuration();
    var newestFirst = bids(new Bid(SECOND_JOB, 5), new Bid(FIRST_JOB, 5));
    var port = port(view -> view.round() == 2 && view.bot().number() == 1 ? newestFirst : idle());

    var log = play(MATCH, configuration, port);

    assertEquals(
        List.of(
            new EventPayload.JobCompleted(seat(1), FIRST_JOB, 10),
            new EventPayload.JobCompleted(seat(1), SECOND_JOB, 10)),
        ofType(log, EventType.JOB_COMPLETED));
  }

  @Test
  void deadlinesMissedTogetherAppearPerBotInArrivalOrder() {
    var jobs =
        new JobStreamSettings(1, new IntRange(1, 1), new IntRange(0, 1), new IntRange(10, 10));
    var configuration =
        match().rounds(2).jobs(jobs).seed(SEED_OF_A_SHARED_DEADLINE).configuration();

    var log = play(MATCH, configuration, seats(idle(), idle()));

    assertEquals(
        List.of(
            new EventPayload.JobArrived(new Job(SECOND_JOB, 1, 2, 10)),
            new EventPayload.ClearingPriceSet(1),
            new EventPayload.DeadlineMissed(seat(1), FIRST_JOB),
            new EventPayload.DeadlineMissed(seat(1), SECOND_JOB),
            new EventPayload.DeadlineMissed(seat(2), FIRST_JOB),
            new EventPayload.DeadlineMissed(seat(2), SECOND_JOB),
            new EventPayload.MatchEnded(List.of(seat(1), seat(2)))),
        ofRound(log, 2));
  }

  @Test
  void roundsGoOnWithJobsAndPricesOnceEveryBotIsBankrupt() {
    var configuration =
        match().credits(10).reserve(3).fee(1, 1).jobs(jobsEvery(2, 2, 5, 10)).configuration();
    var port = seats(thinking(10), thinking(10));

    var log = play(MATCH, configuration, port);

    var price = new EventPayload.ClearingPriceSet(3);
    assertEquals(List.of(price), ofRound(log, 2));
    assertEquals(
        List.of(
            new EventPayload.JobArrived(new Job(SECOND_JOB, 2, 9, 20)),
            price,
            new EventPayload.MatchEnded(List.of())),
        ofRound(log, 3));
    assertEquals(1, port.calls.size());
  }

  @Test
  void asksThePortOnceARoundWithOneViewForEveryActiveBot() {
    var configuration = match().bots(3).credits(10).fee(1, 1).configuration();
    var port = seats(idle(), thinking(10), idle());

    play(MATCH, configuration, port);

    var seatsAsked =
        port.calls.stream().map(views -> views.stream().map(BotView::bot).toList()).toList();
    var survivors = List.of(seat(1), seat(3));
    assertEquals(List.of(List.of(seat(1), seat(2), seat(3)), survivors, survivors), seatsAsked);
  }

  @Test
  void theViewsOfARoundShowTheStateBeforeItsBidsAreResolved() {
    var configuration = match().rounds(2).configuration();
    var port = seats(bids(9), bids(4));

    play(MATCH, configuration, port);

    assertEquals(100, port.view(1, 1).credits());
    assertEquals(2, port.view(1, 1).jobs().getFirst().remaining());
    assertEquals(96, port.view(2, 1).credits());
    assertEquals(1, port.view(2, 1).jobs().getFirst().remaining());
  }

  @Test
  void theObserverIsToldExactlyTheEventsOfTheLogInOrder() {
    var observed = new ArrayList<MatchEvent>();
    var loop = new MatchLoop(port(MatchLoopTest::busyBot));

    var log = loop.play(MATCH, busyMatch(SEED).configuration(), observed::add);

    assertEquals(log.events(), observed);
  }

  @Test
  void theObserverHasTheEventsOfARoundBeforeTheNextRoundIsDecided() {
    var observed = new ArrayList<MatchEvent>();
    var roundsSeenWhenAsked = new ArrayList<Integer>();
    var answers = port(view -> idle());
    DecisionPort watching =
        views -> {
          roundsSeenWhenAsked.add(observed.getLast().round());
          return answers.decide(views);
        };

    new MatchLoop(watching).play(MATCH, match().rounds(3).configuration(), observed::add);

    assertEquals(List.of(0, 1, 2), roundsSeenWhenAsked);
  }

  @Test
  void aFailingPortLeavesPlay() {
    var failure = new IllegalStateException("the runner is gone");
    DecisionPort broken =
        views -> {
          throw failure;
        };
    var loop = new MatchLoop(broken);
    var configuration = match().configuration();

    var thrown = assertThrows(IllegalStateException.class, () -> loop.play(MATCH, configuration));

    assertSame(failure, thrown);
  }

  @Test
  void theStandingsAfterEveryRoundEqualTheStateOfASecondMatch() {
    var configuration = busyMatch(SEED).configuration();
    var log = play(MATCH, configuration, port(MatchLoopTest::busyBot));
    var second = new Match(configuration);
    var port = port(MatchLoopTest::busyBot);
    var expected = openingStandings(configuration);

    while (!second.isFinished()) {
      var result = second.playRound(port);
      result.bots().forEach(bot -> expected.put(bot.bot(), standingAfter(bot)));
      var standings = Standings.of(upToRound(log, result.round()));
      assertEquals(
          expected,
          standings.bots().stream().collect(Collectors.toMap(BotStanding::bot, bot -> bot)),
          "round " + result.round());
    }

    assertTrue(expected.values().stream().anyMatch(BotStanding::bankrupt));
    assertFalse(ofType(log, EventType.JOB_COMPLETED).isEmpty());
  }

  @Test
  void theWinnersAreTheLeadersOfTheLog() {
    var log = play(MATCH, busyMatch(SEED).configuration(), port(MatchLoopTest::busyBot));

    var leaders = Standings.of(log).leaders();
    assertFalse(leaders.isEmpty());
    assertEquals(new EventPayload.MatchEnded(leaders), log.events().getLast().payload());
  }

  private static MatchFixture busyMatch(long seed) {
    var jobs =
        new JobStreamSettings(1, new IntRange(1, 4), new IntRange(0, 6), new IntRange(5, 20));
    return match().bots(8).cores(4).rounds(500).credits(1_000).fee(1, 10).jobs(jobs).seed(seed);
  }

  /** Equal prices force tie draws; seat 7 fails in every third round and seat 8 goes bankrupt. */
  private static Decision busyBot(BotView view) {
    if (view.bot().number() == 7 && view.round() % 3 == 0) {
      return new Decision.Failed(DecisionFailure.EXCEPTION, 5);
    }
    var bids =
        view.jobs().stream()
            .limit(1)
            .filter(job -> view.credits() >= 3)
            .map(job -> new Bid(job.job().id(), 3))
            .toList();
    return new Decision.Bids(bids, view.bot().number() == 8 ? 500 : 5);
  }

  private static Map<BotId, Decision> answerInReverse(List<BotView> views) {
    var answers = new LinkedHashMap<BotId, Decision>();
    views.reversed().forEach(view -> answers.put(view.bot(), busyBot(view)));
    return answers;
  }

  private static EventLog play(MatchId id, MatchConfiguration configuration, DecisionPort port) {
    return new MatchLoop(port).play(id, configuration);
  }

  private static byte[] bytes(EventLog log) {
    return new EventLogSerializer().serialize(log);
  }

  private static String matchField(MatchId id) {
    return "\"match\":\"" + id.value() + "\"";
  }

  private static List<EventPayload> ofRound(EventLog log, int round) {
    return log.events().stream()
        .filter(event -> event.round() == round)
        .map(MatchEvent::payload)
        .toList();
  }

  private static List<EventPayload> ofType(EventLog log, EventType type) {
    return log.events().stream()
        .map(MatchEvent::payload)
        .filter(payload -> payload.type() == type)
        .toList();
  }

  private static EventLog upToRound(EventLog log, int round) {
    return new EventLog(
        log.match(), log.events().stream().filter(event -> event.round() <= round).toList());
  }

  private static Map<BotId, BotStanding> openingStandings(MatchConfiguration configuration) {
    long credits = configuration.economy().startingCredits();
    return IntStream.rangeClosed(1, configuration.format().bots())
        .mapToObj(number -> new BotStanding(seat(number), credits, false))
        .collect(Collectors.toMap(BotStanding::bot, bot -> bot));
  }

  private static BotStanding standingAfter(BotRoundResult result) {
    return new BotStanding(result.bot(), result.credits(), result.bankrupt());
  }

  private static EventPayload submitted(int bot, long price) {
    return new EventPayload.BidSubmitted(sealed(bot, price));
  }

  private static SealedBid sealed(int bot, long price) {
    return new SealedBid(seat(bot), FIRST_JOB, price);
  }
}
