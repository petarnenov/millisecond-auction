package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyBid;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.util.ArrayList;
import java.util.List;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Value;

/** Turns the hostile value that decide returned into bids and memory, or into a failure. */
final class StrategyOutputReader {

  private static final class RejectedOutput extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final StrategyFailure reason;

    RejectedOutput(StrategyFailure reason) {
      super(null, null, false, false);
      this.reason = reason;
    }
  }

  private final StrategyLimits limits;
  private final HardenedContext context;
  private final ExecutionMeter meter;

  StrategyOutputReader(StrategyLimits limits, HardenedContext context, ExecutionMeter meter) {
    this.limits = limits;
    this.context = context;
    this.meter = meter;
  }

  StrategyResult read(Value returned) {
    meter.forgetEscapedError();
    try {
      require(context.isObject(returned) && !context.isPromise(returned));
      List<StrategyBid> bids = bids(context.property(returned, "bids"));
      StrategyMemory memory = memory(context.property(returned, "memory"));
      return new StrategyResult.Decided(bids, memory, meter.executedStatements());
    } catch (RejectedOutput rejected) {
      return new StrategyResult.Failed(rejected.reason, meter.executedStatements());
    } catch (PolyglotException error) {
      meter.observe(error);
      return new StrategyResult.Failed(reasonOf(error), meter.executedStatements());
    }
  }

  private List<StrategyBid> bids(Value value) {
    require(context.isArray(value));
    String text = context.stringify(value).orElseThrow(StrategyOutputReader::invalid);
    requireLength(text, limits.bidsLength());
    Value plain = context.parse(text);
    require(context.isArray(plain));
    List<StrategyBid> bids = new ArrayList<>();
    for (long index = 0; index < plain.getArraySize(); index++) {
      bids.add(bid(plain.getArrayElement(index)));
    }
    return bids;
  }

  private StrategyBid bid(Value value) {
    require(context.isObject(value));
    Value jobId = context.property(value, "jobId");
    Value price = context.property(value, "price");
    require(jobId.isNumber() && jobId.fitsInInt());
    require(price.isNumber() && price.fitsInLong() && isSafeInteger(price.asLong()));
    return new StrategyBid(jobId.asInt(), price.asLong());
  }

  private StrategyMemory memory(Value value) {
    return context
        .stringify(value)
        .map(text -> {
          requireLength(text, limits.memoryLength());
          return new StrategyMemory(text);
        })
        .orElse(StrategyMemory.NONE);
  }

  /**
   * A RangeError means a text the language cannot build. Only a cycle or a BigInt that JSON itself
   * refused is invalid output. A built-in used as a getter or toJSON also throws a TypeError
   * without any guest frame, so only the start of the engine text tells JSON's two errors apart.
   */
  private StrategyFailure reasonOf(PolyglotException error) {
    Value thrown = error.getGuestObject();
    if (thrown == null) {
      return StrategyFailure.EXCEPTION;
    }
    if (context.isRangeError(thrown)) {
      return StrategyFailure.LIMIT_EXCEEDED;
    }
    return context.isTypeError(thrown) && !meter.errorLeftStrategy() && isRefusedByJson(error)
        ? StrategyFailure.INVALID_OUTPUT
        : StrategyFailure.EXCEPTION;
  }

  private static boolean isRefusedByJson(PolyglotException error) {
    String message = error.getMessage();
    return message != null
        && (message.startsWith("TypeError: Converting circular structure")
            || message.startsWith("TypeError: Do not know how to serialize a BigInt"));
  }

  private static boolean isSafeInteger(long value) {
    return value >= -StrategyInput.MAX_SAFE_INTEGER && value <= StrategyInput.MAX_SAFE_INTEGER;
  }

  private static void requireLength(String text, int limit) {
    if (text.length() > limit) {
      throw new RejectedOutput(StrategyFailure.LIMIT_EXCEEDED);
    }
  }

  private static void require(boolean valid) {
    if (!valid) {
      throw invalid();
    }
  }

  private static RejectedOutput invalid() {
    return new RejectedOutput(StrategyFailure.INVALID_OUTPUT);
  }
}
