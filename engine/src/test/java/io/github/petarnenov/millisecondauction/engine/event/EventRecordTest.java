package io.github.petarnenov.millisecondauction.engine.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Constructor limits of the records of an event. */
class EventRecordTest {
  private static final MatchId MATCH = new MatchId(new UUID(0, 1));
  private static final EventPayload PAYLOAD = new EventPayload.ClearingPriceSet(1);
  private static final BotId BOT = new BotId(1);
  private static final JobId JOB = new JobId(1);
  private static final SealedBid BID = new SealedBid(BOT, JOB, 1);

  @Test
  void rejectsAMatchIdWithoutAValue() {
    assertThrows(IllegalArgumentException.class, () -> new MatchId(null));
  }

  @Test
  void rejectsAnEngineVersionBelowOne() {
    assertThrows(IllegalArgumentException.class, () -> new EngineVersion(0));
  }

  @Test
  void rejectsASequenceNumberBelowOne() {
    assertThrows(IllegalArgumentException.class, () -> new MatchEvent(MATCH, 0, 0, PAYLOAD));
  }

  @Test
  void rejectsARoundBelowZero() {
    assertThrows(IllegalArgumentException.class, () -> new MatchEvent(MATCH, 1, -1, PAYLOAD));
  }

  static Stream<Named<Executable>> payloadsBeyondALimit() {
    return Stream.of(
        Named.of("no starting credits", () -> started(0, 1)),
        Named.of("negative reserve price", () -> started(1, -1)),
        Named.of("negative clearing price", () -> new EventPayload.ClearingPriceSet(-1)),
        Named.of("negative paid price", () -> new EventPayload.BidWon(BID, -1)),
        Named.of("negative reward", () -> new EventPayload.JobCompleted(BOT, JOB, -1)),
        Named.of("charged fee of zero", () -> new EventPayload.ThinkingFeeCharged(BOT, 0)));
  }

  @ParameterizedTest
  @MethodSource("payloadsBeyondALimit")
  void rejectsAPayloadBeyondItsLimit(Executable construction) {
    assertThrows(IllegalArgumentException.class, construction);
  }

  static Stream<Arguments> valuesAtALimit() {
    return Stream.of(
        atLimit("starting credits", 1, () -> started(1, 1).startingCredits()),
        atLimit("reserve price", 0, () -> started(1, 0).reservePrice()),
        atLimit("clearing price", 0, () -> new EventPayload.ClearingPriceSet(0).price()),
        atLimit("paid price", 0, () -> new EventPayload.BidWon(BID, 0).paid()),
        atLimit("reward", 0, () -> new EventPayload.JobCompleted(BOT, JOB, 0).reward()),
        atLimit("charged fee", 1, () -> new EventPayload.ThinkingFeeCharged(BOT, 1).fee()));
  }

  private static Arguments atLimit(String name, long limit, LongSupplier stored) {
    return arguments(Named.of(name, stored), limit);
  }

  @ParameterizedTest
  @MethodSource("valuesAtALimit")
  void keepsAValueAtItsLimit(LongSupplier stored, long limit) {
    assertEquals(limit, stored.getAsLong());
  }

  private static EventPayload.MatchStarted started(long startingCredits, long reservePrice) {
    return new EventPayload.MatchStarted(
        EngineVersion.CURRENT, new MatchFormat(2, 1, 1, 10), startingCredits, reservePrice);
  }

  @Test
  void theEndOfAMatchKeepsItsOwnCopyOfTheWinners() {
    var winners = new ArrayList<>(List.of(new BotId(1)));
    var ended = new EventPayload.MatchEnded(winners);

    winners.clear();

    assertEquals(List.of(new BotId(1)), ended.winners());
  }
}
