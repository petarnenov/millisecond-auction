package io.github.petarnenov.millisecondauction.api.application.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The trial match, with scripted bots behind the port. */
@Timeout(value = 1, unit = TimeUnit.MINUTES)
class ValidateStrategyTest {

  private static final BotId SUBMITTED = new BotId(1);
  private static final StrategyCode CODE = new StrategyCode("submitted");
  private static final Decision NO_BIDS = new Decision.Bids(List.of(), 0);
  private static final Decision FAILED = new Decision.Failed(DecisionFailure.EXCEPTION, 0);

  @Test
  void playsFiveRoundsAgainstGreedy() {
    var ports = new ScriptedPorts(views -> decideAll(views, NO_BIDS));

    var result = new ValidateStrategy(ports).validate(CODE);

    assertTrue(result.valid());
    assertEquals(5, result.rounds());
    assertEquals(
        List.of(Map.of(SUBMITTED, CODE.source(), new BotId(2), HouseBot.GREEDY.source())),
        ports.opened);
  }

  @ParameterizedTest
  @EnumSource(StrategyFailure.class)
  void namesTheReasonOfThePortRatherThanThatOfTheEngine(StrategyFailure reason) {
    var ports = new ScriptedPorts(views -> decideAll(views, NO_BIDS, FAILED));
    ports.reason = Optional.of(reason);

    var result = new ValidateStrategy(ports).validate(CODE);

    var expected = new ValidationProblem(ValidationProblem.Code.valueOf(reason.name()), 1);
    assertEquals(new ValidationResult(0, Optional.of(expected)), result);
  }

  @ParameterizedTest
  @EnumSource(DecisionFailure.class)
  void namesTheReasonOfTheEngineWhenThePortKnowsNone(DecisionFailure failure) {
    var failed = new Decision.Failed(failure, 0);
    var ports = new ScriptedPorts(views -> decideAll(views, NO_BIDS, failed));

    var result = new ValidateStrategy(ports).validate(CODE);

    var expected = new ValidationProblem(ValidationProblem.Code.valueOf(failure.name()), 1);
    assertEquals(new ValidationResult(0, Optional.of(expected)), result);
  }

  @Test
  void namesBidsThatOnlyTheEngineRefuses() {
    var unknownJob = new Decision.Bids(List.of(new Bid(new JobId(999), 1)), 0);
    var ports = new ScriptedPorts(views -> decideAll(views, NO_BIDS, unknownJob));

    var result = new ValidateStrategy(ports).validate(CODE);

    var expected = new ValidationProblem(ValidationProblem.Code.INVALID_OUTPUT, 1);
    assertEquals(new ValidationResult(0, Optional.of(expected)), result);
  }

  @Test
  void countsTheRoundsAnsweredBeforeTheFailure() {
    var ports =
        new ScriptedPorts(
            views -> decideAll(views, NO_BIDS, views.getFirst().round() == 3 ? FAILED : NO_BIDS));

    var result = new ValidateStrategy(ports).validate(CODE);

    var expected = new ValidationProblem(ValidationProblem.Code.EXCEPTION, 3);
    assertEquals(new ValidationResult(2, Optional.of(expected)), result);
  }

  @Test
  void ignoresAFailureOfTheOpponent() {
    var ports = new ScriptedPorts(views -> decideAll(views, FAILED, NO_BIDS));

    var result = new ValidateStrategy(ports).validate(CODE);

    assertEquals(new ValidationResult(5, Optional.empty()), result);
  }

  @Test
  void endsAValidTrialEarlyWhenTheSubmittedBotGoesBankrupt() {
    var roundsAsked = new ArrayList<Integer>();
    var ports =
        new ScriptedPorts(views -> {
          if (views.getFirst().bot().equals(SUBMITTED)) {
            roundsAsked.add(views.getFirst().round());
          }
          return spendAll(views);
        });

    var result = new ValidateStrategy(ports).validate(CODE);

    assertTrue(result.valid());
    assertTrue(result.rounds() < 5, "the bot did not go bankrupt: " + result);
    assertEquals(result.rounds(), roundsAsked.size());
  }

  @Test
  void reportsAVoidedTrialAsUnavailableAndStaysUsable() {
    var voided = new MatchVoidedException();
    var ports = new ScriptedPorts(views -> decideAll(views, NO_BIDS));
    ports.nextFailure = voided;
    var validate = new ValidateStrategy(ports);

    var reported =
        assertThrows(ValidationUnavailableException.class, () -> validate.validate(CODE));

    assertSame(voided, reported.getCause());
    // Another thread, because a lock that was not released would still admit this one.
    var next = CompletableFuture.supplyAsync(() -> validate.validate(CODE));
    assertTrue(next.join().valid());
  }

  @Test
  void runsOneTrialAtATime() throws InterruptedException {
    var firstIsInside = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var ports =
        new ScriptedPorts(views -> {
          firstIsInside.countDown();
          await(release);
          return decideAll(views, NO_BIDS);
        });
    var validate = new ValidateStrategy(ports);
    var first = Thread.ofPlatform().start(() -> validate.validate(CODE));
    firstIsInside.await();

    var second = Thread.ofPlatform().start(() -> validate.validate(CODE));
    while (second.getState() != Thread.State.WAITING
        && second.getState() != Thread.State.TERMINATED) {
      Thread.onSpinWait();
    }

    assertEquals(1, ports.opened.size());
    release.countDown();
    first.join();
    second.join();
    assertEquals(2, ports.opened.size());
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await();
    } catch (InterruptedException interrupted) {
      throw new IllegalStateException(interrupted);
    }
  }

  private static Map<BotId, Decision> decideAll(List<BotView> views, Decision decision) {
    return decideAll(views, decision, decision);
  }

  private static Map<BotId, Decision> decideAll(
      List<BotView> views, Decision opponent, Decision submitted) {
    Map<BotId, Decision> decisions = new LinkedHashMap<>();
    views.forEach(
        view -> decisions.put(view.bot(), view.bot().equals(SUBMITTED) ? submitted : opponent));
    return decisions;
  }

  // The submitted bot bids all it has on four slices that finish no job, so no reward returns; one
  // equal bid of the opponent makes that price the clearing price.
  private static Map<BotId, Decision> spendAll(List<BotView> views) {
    Map<BotId, Decision> decisions = new LinkedHashMap<>(decideAll(views, NO_BIDS));
    var present = views.stream().filter(view -> view.bot().equals(SUBMITTED)).findFirst();
    if (present.isEmpty()) {
      return decisions;
    }
    var submitted = present.get();
    long price = submitted.credits() / 4;
    List<Bid> bids = new ArrayList<>();
    for (var open : submitted.jobs()) {
      for (int slice = 1; slice < open.remaining() && bids.size() < 4; slice++) {
        bids.add(new Bid(open.job().id(), price));
      }
    }
    if (bids.size() == 4) {
      decisions.put(SUBMITTED, new Decision.Bids(bids, 0));
      views.stream()
          .filter(view -> !view.bot().equals(SUBMITTED))
          .forEach(
              view -> decisions.put(view.bot(), new Decision.Bids(List.of(bids.getFirst()), 0)));
    }
    return decisions;
  }

  /** Ports whose bots answer by one script, and which record what they were opened with. */
  private static final class ScriptedPorts implements TrialPorts {

    private final Function<List<BotView>, Map<BotId, Decision>> script;
    private final List<Map<BotId, StrategySource>> opened = new ArrayList<>();
    private Optional<StrategyFailure> reason = Optional.empty();
    private RuntimeException nextFailure;

    ScriptedPorts(Function<List<BotView>, Map<BotId, Decision>> script) {
      this.script = script;
    }

    @Override
    public TrialPort open(Map<BotId, StrategySource> strategiesBySeat) {
      opened.add(strategiesBySeat);
      return new TrialPort() {
        @Override
        public Map<BotId, Decision> decide(List<BotView> views) {
          if (nextFailure != null) {
            var failure = nextFailure;
            nextFailure = null;
            throw failure;
          }
          return script.apply(views);
        }

        @Override
        public Optional<StrategyFailure> failureOf(BotId bot) {
          return bot.equals(SUBMITTED) ? reason : Optional.empty();
        }
      };
    }
  }
}
