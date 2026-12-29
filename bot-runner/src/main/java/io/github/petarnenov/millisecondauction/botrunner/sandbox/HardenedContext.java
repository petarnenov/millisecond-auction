package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.Optional;
import java.util.stream.Collectors;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Engine;
import org.graalvm.polyglot.EnvironmentAccess;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.io.IOAccess;

/** A script context with every permission denied, used for one call. */
final class HardenedContext implements AutoCloseable {

  static final class RejectedMemory extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;

    RejectedMemory(String reason) {
      super(reason);
    }
  }

  // Runs before the strategy: captures the built-ins the sandbox needs, so that the strategy
  // cannot replace them, and removes clocks, randomness and finalization.
  private static final String PRELUDE =
      """
      (() => {
        const { parse, stringify } = JSON;
        const { isArray } = Array;
        const hasInstance = Function.prototype[Symbol.hasInstance];
        const captured = {
          parse,
          stringify,
          isArray,
          property: (target, name) => target[name],
          isObject: value => typeof value === 'object' && value !== null,
          isPromise: hasInstance.bind(Promise),
          isRangeError: hasInstance.bind(RangeError),
          isTypeError: hasInstance.bind(TypeError),
        };
        for (const name of ['Date', 'WeakRef', 'FinalizationRegistry', 'Intl',
            'SharedArrayBuffer', 'Atomics']) {
          delete globalThis[name];
        }
        delete Math.random;
        return captured;
      })()
      """;

  private final Context context;
  private final StrategyLimits limits;
  private final Value captured;

  private HardenedContext(Context context, StrategyLimits limits) {
    this.context = context;
    this.limits = limits;
    this.captured =
        context.eval(Source.newBuilder("js", PRELUDE, "prelude.js").internal(true).buildLiteral());
  }

  static HardenedContext open(Engine engine, StrategyLimits limits) {
    // Host class lookup stays unset: setting any filter makes the global Java appear.
    Context context =
        Context.newBuilder("js")
            .engine(engine)
            .allowExperimentalOptions(true)
            .allowHostAccess(HostAccess.NONE)
            .allowPolyglotAccess(PolyglotAccess.NONE)
            .allowIO(IOAccess.NONE)
            .allowEnvironmentAccess(EnvironmentAccess.NONE)
            .allowCreateThread(false)
            .allowCreateProcess(false)
            .allowNativeAccess(false)
            .allowHostClassLoading(false)
            .allowInnerContextOptions(false)
            .option("js.esm-eval-returns-exports", "true")
            // Keeps one built-in from requesting a huge block; a RangeError in the script.
            .option("js.string-length-limit", "65536")
            .option("js.max-typed-array-length", "1000000")
            .option("js.graal-builtin", "false")
            .option("js.polyglot-builtin", "false")
            .option("js.java-package-globals", "false")
            .option("js.load", "false")
            .option("js.print", "false")
            .option("js.console", "false")
            .option("js.intl-402", "false")
            .option("js.shared-array-buffer", "false")
            .option("js.atomics", "false")
            .option("js.locale", "en-US")
            .option("js.timezone", "UTC")
            .build();
    return new HardenedContext(context, limits);
  }

  /** The argument of decide; a memory that is too long or not JSON is an error of the caller. */
  Value scriptInput(StrategyInput input) {
    Value memory = parsedMemory(input.memory().json());
    Value argument = parse(json(input));
    argument.putMember("memory", memory);
    return argument;
  }

  /** Parses the strategy module without running any of it. */
  void parse(StrategySource source) {
    context.parse(module(source));
  }

  /** The exports of the strategy module. */
  Value load(StrategySource source) {
    return context.eval(module(source));
  }

  Value parse(String json) {
    return captured.getMember("parse").execute(json);
  }

  /** Empty where JSON has no text for the value, such as for a function. */
  Optional<String> stringify(Value value) {
    Value text = captured.getMember("stringify").execute(value);
    return text.isString() ? Optional.of(text.asString()) : Optional.empty();
  }

  Value property(Value target, String name) {
    return captured.getMember("property").execute(target, name);
  }

  boolean isArray(Value value) {
    return test("isArray", value);
  }

  boolean isObject(Value value) {
    return test("isObject", value);
  }

  boolean isPromise(Value value) {
    return test("isPromise", value);
  }

  boolean isRangeError(Value value) {
    return test("isRangeError", value);
  }

  boolean isTypeError(Value value) {
    return test("isTypeError", value);
  }

  /** Can block for ever on an uncancellable built-in. */
  void cancel() {
    context.close(true);
  }

  @Override
  public void close() {
    context.close();
  }

  private static Source module(StrategySource source) {
    return Source.newBuilder("js", source.code(), "strategy.mjs")
        .mimeType("application/javascript+module")
        .buildLiteral();
  }

  private boolean test(String predicate, Value value) {
    return captured.getMember(predicate).execute(value).asBoolean();
  }

  private Value parsedMemory(String json) {
    if (json.length() > limits.memoryLength()) {
      throw new RejectedMemory("memory is longer than the limit");
    }
    try {
      return parse(json);
    } catch (PolyglotException notJson) {
      throw new RejectedMemory("memory is not JSON");
    }
  }

  private static String json(StrategyInput input) {
    String jobs =
        input.jobs().stream().map(HardenedContext::json).collect(Collectors.joining(",", "[", "]"));
    String lastClearingPrice =
        input.lastClearingPrice().isPresent()
            ? Long.toString(input.lastClearingPrice().getAsLong())
            : "null";
    return "{\"round\":"
        + input.round()
        + ",\"credits\":"
        + input.credits()
        + ",\"cores\":"
        + input.cores()
        + ",\"jobs\":"
        + jobs
        + ",\"lastClearingPrice\":"
        + lastClearingPrice
        + "}";
  }

  private static String json(StrategyJob job) {
    return "{\"id\":"
        + job.id()
        + ",\"remaining\":"
        + job.remaining()
        + ",\"deadline\":"
        + job.deadline()
        + ",\"reward\":"
        + job.reward()
        + "}";
  }
}
