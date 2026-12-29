package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.assertFailure;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.assertMemory;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decide;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decideBody;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decided;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.fixture;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.input;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.inputWithMemory;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.stoppedWithTheWholeCharge;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyBid;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.time.Duration;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.graalvm.polyglot.Engine;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class StrategySandboxTest {

  @AutoClose private static final StrategySandbox SANDBOX = new StrategySandbox();

  private static final String SECRET = "distinctive-7f3a9c";
  private static final int MEMORY_LIMIT = StrategyLimits.DEFAULT.memoryLength();
  private static final long SMALL_STACK_BYTES = 1L << 20;
  private static final Duration THREAD_END = Duration.ofSeconds(60);

  // A built-in that runs no statement and can be cancelled.
  private static final String ENDLESS_REGEX = "/^(a+)+\\1$/.test('a'.repeat(40) + 'b');";

  @Test
  void runsTheSampleStrategy() throws InterruptedException {
    var result = decided(SANDBOX, fixture("sample/intent"));

    assertEquals(List.of(new StrategyBid(7, 40)), result.bids());
  }

  @Test
  void passesEveryInputFieldToTheStrategy() throws InterruptedException {
    var input =
        new StrategyInput(
            3,
            StrategyInput.MAX_SAFE_INTEGER,
            4,
            List.of(new StrategyJob(1, 2, 3, 4), new StrategyJob(5, 0, 6, 7)),
            OptionalLong.of(12),
            new StrategyMemory("{\"seen\":[1]}"));

    var result =
        SANDBOX.decide(
            decideBody("return { bids: [], memory: input };"), input, StrategyLimits.DEFAULT);

    String expected =
        "{\"round\":3,\"credits\":9007199254740991,\"cores\":4,\"jobs\":["
            + "{\"id\":1,\"remaining\":2,\"deadline\":3,\"reward\":4},"
            + "{\"id\":5,\"remaining\":0,\"deadline\":6,\"reward\":7}],"
            + "\"lastClearingPrice\":12,\"memory\":{\"seen\":[1]}}";
    assertEquals(new StrategyMemory(expected), ((StrategyResult.Decided) result).memory());
  }

  @Test
  void passesNullMemoryAndNullClearingPriceInTheFirstRound() throws InterruptedException {
    assertMemory(
        SANDBOX,
        "[true,true]",
        decideBody(
            "return { bids: [], memory:"
                + " [input.memory === null, input.lastClearingPrice === null] };"));
  }

  @Test
  void carriesMemoryToTheNextCall() throws InterruptedException {
    var counter = decideBody("return { bids: [], memory: (input.memory ?? 0) + 1 };");
    var first = decided(SANDBOX, counter);

    var second =
        SANDBOX.decide(counter, inputWithMemory(first.memory().json()), StrategyLimits.DEFAULT);

    assertEquals(new StrategyMemory("2"), ((StrategyResult.Decided) second).memory());
  }

  @Test
  void readsTheOutputWithBuiltInsTheStrategyCannotReplace() throws InterruptedException {
    var result =
        decided(
            SANDBOX,
            decideBody(
                "JSON.stringify = () => '[]'; JSON.parse = () => []; Array.isArray = () => false;"
                    + " Object.prototype.toString = () => 'x';"
                    + " return { bids: [{ jobId: 1, price: 2 }], memory: [3] };"));

    assertEquals(List.of(new StrategyBid(1, 2)), result.bids());
    assertEquals(new StrategyMemory("[3]"), result.memory());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "export function decide( {",
        "export function decide() { return ; ) }",
        "let price = 1; let price = 2; export function decide() {}"
      })
  void reportsSourceThatCannotBeParsedAsASyntaxError(String code) throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.SYNTAX_ERROR, new StrategySource(code));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "export function other() {}",
        "export const decide = 1;",
        "function decide() {}",
        "export default function decide() {}"
      })
  void reportsAModuleWithoutAnExportedDecideFunction(String code) throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.MISSING_DECIDE, new StrategySource(code));
  }

  // A SyntaxError of running code is not one of the parser, even before any statement is counted.
  @ParameterizedTest
  @ValueSource(
      strings = {
        "throw new SyntaxError(); export function decide() {}",
        "JSON.parse('{'); export function decide() {}",
        "export function decide(input, x = JSON.parse('{')) {}",
        "export function decide() { throw new SyntaxError(); }",
        "export function decide() { eval('('); }"
      })
  void reportsASyntaxErrorThrownByRunningCodeAsAnException(String code)
      throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.EXCEPTION, new StrategySource(code));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "throw new Error(); export function decide() {}",
        "export function decide() { throw new Error(); }",
        "export function decide() { throw new TypeError(); }",
        "export function decide() { throw new RangeError(); }",
        "export function decide() { throw null; }"
      })
  void reportsABrokenStrategyAsAnException(String code) throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.EXCEPTION, new StrategySource(code));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "export function decide() { throw new Error('" + SECRET + "'); }",
        "export function decide() { throw '" + SECRET + "'; }",
        "export function decide() { return { get bids() { throw new Error('"
            + SECRET
            + "'); } }; }",
      })
  void leavesNoErrorTextInTheResult(String code) throws InterruptedException {
    var result = decide(SANDBOX, new StrategySource(code));

    assertFalse(result.toString().contains(SECRET), result.toString());
    assertFailure(SANDBOX, StrategyFailure.EXCEPTION, new StrategySource(code));
  }

  @Test
  void leavesNoErrorTextInTheResultOfASyntaxError() throws InterruptedException {
    var code = new StrategySource("export function decide( { " + SECRET);

    var result = decide(SANDBOX, code);

    assertFalse(result.toString().contains(SECRET), result.toString());
    assertFailure(SANDBOX, StrategyFailure.SYNTAX_ERROR, code);
  }

  @Test
  void decidesAStrategyWithDeeplyNestedParentheses() throws InterruptedException {
    assertEquals(List.of(), decided(SANDBOX, deeplyNested()).bids());
  }

  // This nesting fits the stack of a call thread of the sandbox, so the test needs a smaller one.
  @Test
  void reportsAParserThatRanOutOfStackAsALimitAndNotAsASyntaxError() throws Exception {
    try (var engine =
        Engine.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build()) {
      var stopped = onASmallStack(engine, deeplyNested());
      var next = onASmallStack(engine, decideBody("return { bids: [] };"));

      assertEquals(stoppedWithTheWholeCharge(), stopped);
      assertInstanceOf(StrategyResult.Decided.class, next);
    }
  }

  private static StrategySource deeplyNested() {
    int depth = 32_000;
    return new StrategySource(
        "export function decide() { return { bids: [] }; }\nconst x = "
            + "(".repeat(depth)
            + "1"
            + ")".repeat(depth));
  }

  private static StrategyResult onASmallStack(Engine engine, StrategySource source)
      throws InterruptedException, ExecutionException {
    var limits = StrategyLimits.DEFAULT;
    var call = new StrategyCall(engine, limits, new ExecutionMeter(limits));
    var task = new FutureTask<>(() -> call.run(source, input()).result());
    new Thread(null, task, "small-stack", SMALL_STACK_BYTES).start();
    return task.get();
  }

  @Test
  void acceptsInputMemoryAtTheLimit() throws InterruptedException {
    var memory = "\"" + "a".repeat(MEMORY_LIMIT - 2) + "\"";

    var result =
        SANDBOX.decide(
            decideBody("return { bids: [] };"), inputWithMemory(memory), StrategyLimits.DEFAULT);

    assertEquals(new StrategyResult.Decided(List.of(), StrategyMemory.NONE, 1), result);
  }

  static Stream<String> unusableInputMemory() {
    return Stream.of("\"" + "a".repeat(MEMORY_LIMIT - 1) + "\"", "{", "", "undefined");
  }

  @ParameterizedTest
  @MethodSource("unusableInputMemory")
  void treatsUnusableInputMemoryAsAnErrorOfTheCaller(String memory) {
    var neverLoaded = new StrategySource("not a script {");

    assertThrows(
        IllegalArgumentException.class,
        () -> SANDBOX.decide(neverLoaded, inputWithMemory(memory), StrategyLimits.DEFAULT));
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(
        NullPointerException.class, () -> SANDBOX.decide(null, input(), StrategyLimits.DEFAULT));
    assertThrows(
        NullPointerException.class,
        () -> SANDBOX.decide(decideBody("return 1;"), null, StrategyLimits.DEFAULT));
    assertThrows(
        NullPointerException.class, () -> SANDBOX.decide(decideBody("return 1;"), input(), null));
  }

  @Test
  void appliesTheLimitsOfEachCall() throws InterruptedException {
    var twoStatements = decideBody("const price = 1; return { bids: [] };");
    var oneStatement = new StrategyLimits(1, 256L << 20, 1_000, 65_536, 16_384, 4_096);

    var limited = SANDBOX.decide(twoStatements, input(), oneStatement);
    var unlimited = SANDBOX.decide(twoStatements, input(), StrategyLimits.DEFAULT);

    assertEquals(new StrategyResult.Failed(StrategyFailure.LIMIT_EXCEEDED, 1), limited);
    assertEquals(new StrategyResult.Decided(List.of(), StrategyMemory.NONE, 2), unlimited);
  }

  @Test
  void refusesACallAfterClose() {
    var closed = new StrategySandbox();
    closed.close();

    assertThrows(
        IllegalStateException.class,
        () -> closed.decide(decideBody("return 1;"), input(), StrategyLimits.DEFAULT));
  }

  @Test
  void ignoresASecondClose() {
    var closed = new StrategySandbox();
    closed.close();

    assertDoesNotThrow(closed::close);
  }

  @Test
  void cancelsAnInterruptedCallAndClosesOnceItsThreadHasEnded() throws InterruptedException {
    var interrupted = new StrategySandbox();
    var call =
        new FutureTask<>(
            () -> interrupted.decide(decideBody(ENDLESS_REGEX), input(), StrategyLimits.DEFAULT));
    var caller = Thread.ofPlatform().start(call);
    var callThread = awaitThreadInRegex();

    assertThrows(IllegalStateException.class, interrupted::close);
    caller.interrupt();

    var failure = assertThrows(ExecutionException.class, call::get);
    assertEquals(InterruptedException.class, failure.getCause().getClass());
    assertTrue(callThread.join(THREAD_END));
    assertDoesNotThrow(interrupted::close);
  }

  private static Thread awaitThreadInRegex() {
    while (!Thread.currentThread().isInterrupted()) {
      for (var entry : Thread.getAllStackTraces().entrySet()) {
        if (entry.getKey().getName().matches("strategy-\\d+")
            && Stream.of(entry.getValue())
                .anyMatch(frame -> frame.getClassName().contains(".regex."))) {
          return entry.getKey();
        }
      }
      Thread.onSpinWait();
    }
    return fail("no strategy thread reached the regex built-in");
  }
}
