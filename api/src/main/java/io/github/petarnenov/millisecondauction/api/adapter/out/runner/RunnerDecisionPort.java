package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.api.application.strategy.TrialPort;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Asks a runner process for the decisions of one match, and keeps the memory of its bots. Not safe
 * for concurrent rounds.
 */
public final class RunnerDecisionPort implements TrialPort {

  /** Time for all answers of one round; the start of a runner is not part of it. */
  public static final Duration DEFAULT_SAFETY_STOP = Duration.ofSeconds(10);

  private static final StrategyLimits LIMITS = StrategyLimits.DEFAULT;

  private final RunnerHost host;
  private final Map<BotId, StrategySource> sources;
  private final Duration safetyStop;
  private final Map<BotId, StrategyMemory> memories = new HashMap<>();

  private final Map<BotId, StrategyFailure> lastFailures = new HashMap<>();

  public RunnerDecisionPort(RunnerHost host, Map<BotId, StrategySource> sources) {
    this(host, sources, DEFAULT_SAFETY_STOP);
  }

  public RunnerDecisionPort(
      RunnerHost host, Map<BotId, StrategySource> sources, Duration safetyStop) {
    this.host = Objects.requireNonNull(host, "host");
    this.sources = Map.copyOf(sources);
    this.safetyStop = Objects.requireNonNull(safetyStop, "safetyStop");
  }

  @Override
  public Map<BotId, Decision> decide(List<BotView> views) {
    Map<BotId, StrategyResult> results = new LinkedHashMap<>();
    Map<BotId, DecisionRequest> requests = new LinkedHashMap<>();
    for (BotView view : views) {
      DecisionRequest request = request(view);
      // The runner would refuse to read it; this is what the sandbox answers for such a source.
      if (request.source().code().length() > LIMITS.sourceLength()) {
        results.put(view.bot(), new StrategyResult.Failed(StrategyFailure.LIMIT_EXCEEDED, 0));
      } else {
        requests.put(view.bot(), request);
      }
    }
    results.putAll(askRunner(requests));
    results.forEach(this::remember);
    Map<BotId, Decision> decisions = new LinkedHashMap<>();
    results.forEach((bot, result) -> decisions.put(bot, EngineTranslation.decision(result)));
    return decisions;
  }

  @Override
  public Optional<StrategyFailure> failureOf(BotId bot) {
    return Optional.ofNullable(lastFailures.get(bot));
  }

  private DecisionRequest request(BotView view) {
    StrategySource source =
        Objects.requireNonNull(sources.get(view.bot()), "a bot without a strategy");
    StrategyMemory memory = memories.getOrDefault(view.bot(), StrategyMemory.NONE);
    return new DecisionRequest(source, EngineTranslation.input(view, memory), LIMITS);
  }

  // A process that left an answer unknown is retired before the executor closes, because its death
  // ends every call that still waits for it.
  private Map<BotId, StrategyResult> askRunner(Map<BotId, DecisionRequest> requests) {
    if (requests.isEmpty()) {
      return Map.of();
    }
    RunnerProcess runner = liveRunner();
    try (ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor()) {
      try {
        return answers(calls, runner, requests);
      } catch (InterruptedException interrupted) {
        host.retire(runner);
        Thread.currentThread().interrupt();
        throw new MatchVoidedException(interrupted);
      } catch (RuntimeException | Error failure) {
        host.retire(runner);
        throw failure;
      }
    }
  }

  private RunnerProcess liveRunner() {
    try {
      return host.process();
    } catch (IOException failure) {
      throw new MatchVoidedException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new MatchVoidedException(interrupted);
    }
  }

  private Map<BotId, StrategyResult> answers(
      ExecutorService calls, RunnerProcess runner, Map<BotId, DecisionRequest> requests)
      throws InterruptedException {
    List<BotId> bots = new ArrayList<>(requests.size());
    List<Callable<StrategyResult>> exchanges = new ArrayList<>(requests.size());
    requests.forEach((bot, request) -> {
      bots.add(bot);
      exchanges.add(() -> runner.exchange(request));
    });
    List<Future<StrategyResult>> answers =
        calls.invokeAll(exchanges, safetyStop.toNanos(), TimeUnit.NANOSECONDS);
    Map<BotId, StrategyResult> results = new LinkedHashMap<>();
    for (int index = 0; index < bots.size(); index++) {
      results.put(bots.get(index), known(answers.get(index)));
    }
    return results;
  }

  // Only a failed exchange or the safety stop voids; any other failure is a defect and stays one.
  private static StrategyResult known(Future<StrategyResult> answer) {
    return switch (answer.state()) {
      case SUCCESS -> answer.resultNow();
      case CANCELLED ->
          throw new MatchVoidedException(new TimeoutException("the safety stop ended a call"));
      case FAILED -> throw failureOf(answer.exceptionNow());
      case RUNNING -> throw new IllegalStateException("a call outlived the safety stop");
    };
  }

  private static RuntimeException failureOf(Throwable failure) {
    return switch (failure) {
      case IOException unanswered -> new MatchVoidedException(unanswered);
      case RuntimeException defect -> defect;
      case Error fatal -> throw fatal;
      default -> new IllegalStateException("a call to the runner failed", failure);
    };
  }

  private void remember(BotId bot, StrategyResult result) {
    switch (result) {
      case StrategyResult.Decided decided -> {
        memories.put(bot, decided.memory());
        lastFailures.remove(bot);
      }
      case StrategyResult.Failed failed -> lastFailures.put(bot, failed.reason());
    }
  }
}
