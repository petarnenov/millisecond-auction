package io.github.petarnenov.millisecondauction.api.application.match;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.api.application.strategy.StrategyStore;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** How a match is handed over, and what is stored of its end, with fakes behind the ports. */
class PlayMatchTest {

  private static final UUID VERSION = new UUID(2, 2);
  private static final MatchSetup SETUP =
      new MatchSetup(List.of(VERSION, VERSION), 1, new ThinkingFeeRate(0, 1));

  private static final DecisionPorts SILENT_BOTS =
      strategies ->
          views ->
              views.stream()
                  .collect(Collectors.toMap(BotView::bot, view -> new Decision.Bids(List.of(), 1)));

  private final FakeMatchStore matches = new FakeMatchStore();
  private final MatchRecords records = new MatchRecords(matches, new KnownStrategies());
  private final List<Runnable> handedOver = new ArrayList<>();

  @Test
  void storesTheMatchBeforeItIsHandedOverAndPlaysItLater() {
    var atHandOver = new ArrayList<String>();
    Executor executor =
        match -> {
          atHandOver.addAll(matches.calls);
          handedOver.add(match);
        };

    start(SILENT_BOTS, executor);

    assertEquals(List.of("insert"), atHandOver);
    assertEquals(MatchStatus.RUNNING, matches.status);
    handedOver.getFirst().run();
    assertEquals(List.of("insert", "finished", "events", "standings"), matches.calls);
  }

  @Test
  void storesAndPlaysNothingForAVersionThatDoesNotExist() {
    var setup = new MatchSetup(List.of(VERSION, new UUID(3, 3)), 1, new ThinkingFeeRate(0, 1));
    var startMatch = new StartMatch(records, new PlayMatch(SILENT_BOTS, records), handedOver::add);

    assertThrows(UnknownStrategyException.class, () -> startMatch.start(setup));

    assertEquals(List.of(), matches.calls);
    assertEquals(List.of(), handedOver);
  }

  // The next start of the API voids a match that was left like this.
  @Test
  void leavesAStoredMatchRunningWhenItCannotBeHandedOver() {
    var rejection = new RejectedExecutionException("closed");
    Executor closed =
        match -> {
          throw rejection;
        };

    var thrown = assertThrows(RejectedExecutionException.class, () -> start(SILENT_BOTS, closed));

    assertSame(rejection, thrown);
    assertEquals(List.of("insert"), matches.calls);
    assertEquals(MatchStatus.RUNNING, matches.status);
  }

  static Stream<Supplier<Throwable>> failures() {
    return Stream.of(
        () -> new MatchVoidedException(new IllegalStateException("safety stop")),
        () -> new IllegalStateException("defect"),
        () -> new StackOverflowError());
  }

  @ParameterizedTest
  @MethodSource("failures")
  void voidsAMatchThatEndsWithoutAResult(Supplier<Throwable> failure) {
    start(failing(failure.get()), handedOver::add);

    handedOver.getFirst().run();

    assertEquals(List.of("insert", "void"), matches.calls);
    assertEquals(MatchStatus.VOID, matches.status);
  }

  @Test
  void voidsAMatchWhoseResultCannotBeStored() {
    matches.finishFailure = new IllegalStateException("store");
    start(SILENT_BOTS, handedOver::add);

    handedOver.getFirst().run();

    assertEquals(MatchStatus.VOID, matches.status);
  }

  @Test
  void leavesAMatchRunningWhenEvenItsVoidCannotBeStored() {
    matches.voidFailure = new IllegalStateException("store");
    start(failing(new IllegalStateException("defect")), handedOver::add);

    assertDoesNotThrow(handedOver.getFirst()::run);

    assertEquals(MatchStatus.RUNNING, matches.status);
  }

  @Test
  void voidsAnInterruptedMatchWithoutTheInterrupt() {
    DecisionPorts interrupted =
        strategies ->
            views -> {
              Thread.currentThread().interrupt();
              throw new MatchVoidedException(new InterruptedException());
            };
    start(interrupted, handedOver::add);

    handedOver.getFirst().run();

    assertEquals(MatchStatus.VOID, matches.status);
    // An interrupted thread would get no database connection.
    assertFalse(matches.voidedByInterruptedThread);
    Thread.interrupted();
  }

  @Test
  void storesNoResultOfAMatchThatIsNoLongerRunning() {
    start(SILENT_BOTS, handedOver::add);
    matches.status = MatchStatus.VOID;

    handedOver.getFirst().run();

    assertEquals(List.of("insert", "finished"), matches.calls);
    assertEquals(MatchStatus.VOID, matches.status);
  }

  private void start(DecisionPorts ports, Executor executor) {
    new StartMatch(records, new PlayMatch(ports, records), executor).start(SETUP);
  }

  private static DecisionPorts failing(Throwable failure) {
    return strategies ->
        views -> {
          if (failure instanceof Error error) {
            throw error;
          }
          throw (RuntimeException) failure;
        };
  }

  private static final class KnownStrategies implements StrategyStore {

    @Override
    public Optional<StrategyCode> codeOf(UUID versionId) {
      return versionId.equals(VERSION) ? Optional.of(new StrategyCode("code")) : Optional.empty();
    }

    @Override
    public void lock(StrategyName name, StrategyOrigin origin) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<StrategyCode> latestCode(StrategyName name) {
      throw new UnsupportedOperationException();
    }

    @Override
    public StrategyVersion append(StrategyName name, StrategyCode code) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<StrategyVersion> latestVersions() {
      throw new UnsupportedOperationException();
    }
  }
}
