package io.github.petarnenov.millisecondauction.engine.event;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class EventLogSerializerTest {
  private static final MatchId MATCH =
      new MatchId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
  private static final BotId BOT = new BotId(2);
  private static final JobId JOB = new JobId(3);
  private static final SealedBid BID = new SealedBid(BOT, JOB, 9);

  static Stream<Arguments> payloadsAndTheirFields() {
    return Stream.of(
        arguments(
            new EventPayload.MatchStarted(
                EngineVersion.CURRENT, new MatchFormat(8, 4, 500, 10), 1000, 5),
            """
            "type":"MATCH_STARTED","engineVersion":1,"bots":8,"cores":4,"rounds":500,"virtualMillisPerSlice":10,"startingCredits":1000,"reservePrice":5\
            """),
        arguments(
            new EventPayload.JobArrived(new Job(JOB, 4, 12, 40)),
            """
            "type":"JOB_ARRIVED","job":3,"size":4,"deadline":12,"reward":40\
            """),
        arguments(
            new EventPayload.BidSubmitted(BID),
            """
            "type":"BID_SUBMITTED","bot":2,"job":3,"price":9\
            """),
        arguments(
            new EventPayload.DecisionFailed(BOT, DecisionFailure.LIMIT_EXCEEDED),
            """
            "type":"DECISION_FAILED","bot":2,"reason":"LIMIT_EXCEEDED\"\
            """),
        arguments(
            new EventPayload.ClearingPriceSet(Long.MAX_VALUE),
            """
            "type":"CLEARING_PRICE_SET","price":9223372036854775807\
            """),
        arguments(
            new EventPayload.BidWon(BID, 4),
            """
            "type":"BID_WON","bot":2,"job":3,"price":9,"paid":4\
            """),
        arguments(
            new EventPayload.BidLost(BID),
            """
            "type":"BID_LOST","bot":2,"job":3,"price":9\
            """),
        arguments(
            new EventPayload.JobCompleted(BOT, JOB, 40),
            """
            "type":"JOB_COMPLETED","bot":2,"job":3,"reward":40\
            """),
        arguments(
            new EventPayload.DeadlineMissed(BOT, JOB),
            """
            "type":"DEADLINE_MISSED","bot":2,"job":3\
            """),
        arguments(
            new EventPayload.ThinkingFeeCharged(BOT, 7),
            """
            "type":"THINKING_FEE_CHARGED","bot":2,"fee":7\
            """),
        arguments(
            new EventPayload.BotBankrupt(BOT),
            """
            "type":"BOT_BANKRUPT","bot":2\
            """),
        arguments(
            new EventPayload.MatchEnded(List.of(new BotId(1), BOT)),
            """
            "type":"MATCH_ENDED","winners":[1,2]\
            """),
        arguments(
            new EventPayload.MatchEnded(List.of()),
            """
            "type":"MATCH_ENDED","winners":[]\
            """));
  }

  @ParameterizedTest
  @MethodSource("payloadsAndTheirFields")
  void writesOneLineWithTheKeysInAFixedOrder(EventPayload payload, String fields) {
    var log = new EventLog(MATCH, List.of(new MatchEvent(MATCH, 1, 6, payload)));

    var expected =
        """
        {"match":"00000000-0000-0000-0000-000000000001","sequence":1,"round":6,%s}
        """
            .formatted(fields);
    assertBytes(expected, log);
  }

  @ParameterizedTest
  @MethodSource("payloadsAndTheirFields")
  void theLineOfAnEventIsItsLogLineWithoutTheLineFeed(EventPayload payload, String fields) {
    var line = new EventLogSerializer().line(new MatchEvent(MATCH, 1, 6, payload));

    var expected =
        """
        {"match":"00000000-0000-0000-0000-000000000001","sequence":1,"round":6,%s}\
        """
            .formatted(fields);
    assertEquals(expected, line);
  }

  @Test
  void endsEveryEventWithALineFeed() {
    var price = new EventPayload.ClearingPriceSet(1);
    var log =
        new EventLog(
            MATCH, List.of(new MatchEvent(MATCH, 1, 1, price), new MatchEvent(MATCH, 2, 2, price)));

    var expected =
        """
        {"match":"00000000-0000-0000-0000-000000000001","sequence":1,"round":1,"type":"CLEARING_PRICE_SET","price":1}
        {"match":"00000000-0000-0000-0000-000000000001","sequence":2,"round":2,"type":"CLEARING_PRICE_SET","price":1}
        """;
    assertBytes(expected, log);
  }

  private static void assertBytes(String expected, EventLog log) {
    assertArrayEquals(
        expected.getBytes(StandardCharsets.UTF_8), new EventLogSerializer().serialize(log));
  }
}
