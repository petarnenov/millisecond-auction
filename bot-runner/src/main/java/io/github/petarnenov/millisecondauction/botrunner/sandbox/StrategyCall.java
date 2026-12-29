package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.graalvm.polyglot.Engine;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Value;

/** One call from source to result. */
final class StrategyCall {

  private static final Executor CANCELLERS =
      task -> Thread.ofPlatform().daemon().name("strategy-cancel").start(task);

  private final Engine engine;
  private final StrategyLimits limits;
  private final ExecutionMeter meter;
  private final CompletableFuture<HardenedContext> opened = new CompletableFuture<>();

  StrategyCall(Engine engine, StrategyLimits limits, ExecutionMeter meter) {
    this.engine = engine;
    this.limits = limits;
    this.meter = meter;
  }

  MeteredResult run(StrategySource source, StrategyInput input) {
    meter.startAllocation();
    StrategyResult result = attempt(source, input);
    meter.checkAllocation();
    if (meter.isExceeded()) {
      result = failed(StrategyFailure.LIMIT_EXCEEDED);
    }
    return new MeteredResult(result, meter.countAtStop());
  }

  /** Never closes the context on the calling or the executing thread. */
  void cancel() {
    opened.thenAcceptAsync(HardenedContext::cancel, CANCELLERS);
  }

  private StrategyResult attempt(StrategySource source, StrategyInput input) {
    try (HardenedContext context = HardenedContext.open(engine, limits)) {
      opened.complete(context);
      Value argument = context.scriptInput(input);
      if (source.code().length() > limits.sourceLength()) {
        return failed(StrategyFailure.LIMIT_EXCEEDED);
      }
      return decide(context, source, argument);
    } catch (HardenedContext.RejectedMemory rejected) {
      throw rejected;
    } catch (PolyglotException error) {
      meter.observe(error);
      return failed(StrategyFailure.EXCEPTION);
    } catch (OutOfMemoryError error) {
      meter.outOfMemory();
      return failed(StrategyFailure.LIMIT_EXCEEDED);
    } catch (StackOverflowError error) {
      meter.stackExhausted();
      return failed(StrategyFailure.LIMIT_EXCEEDED);
    } catch (RuntimeException internalError) {
      // Hostile code must never crash the caller, whatever the engine throws.
      return failed(StrategyFailure.EXCEPTION);
    }
  }

  private StrategyResult decide(HardenedContext context, StrategySource source, Value argument) {
    // Only the parser's error is a syntax error: running code can throw a SyntaxError of its own.
    try {
      context.parse(source);
    } catch (PolyglotException error) {
      if (!error.isSyntaxError()) {
        throw error;
      }
      meter.observe(error);
      return failed(StrategyFailure.SYNTAX_ERROR);
    }
    Value decide = context.load(source).getMember("decide");
    if (decide == null || !decide.canExecute()) {
      return failed(StrategyFailure.MISSING_DECIDE);
    }
    Value returned = decide.execute(argument);
    if (meter.isExceeded()) {
      return failed(StrategyFailure.LIMIT_EXCEEDED);
    }
    return new StrategyOutputReader(limits, context, meter).read(returned);
  }

  private StrategyResult failed(StrategyFailure reason) {
    return new StrategyResult.Failed(reason, meter.executedStatements());
  }
}
