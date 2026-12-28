package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.assertFailure;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.assertMemory;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decide;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decideBody;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decided;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyBid;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class StrategyOutputTest {

  @AutoClose private static final StrategySandbox SANDBOX = new StrategySandbox();

  private static final int BIDS_LIMIT = StrategyLimits.DEFAULT.bidsLength();
  private static final int MEMORY_LIMIT = StrategyLimits.DEFAULT.memoryLength();
  private static final int SOURCE_LIMIT = StrategyLimits.DEFAULT.sourceLength();
  private static final int PADDED_BID_FRAME = "[{\"jobId\":1,\"price\":1,\"p\":\"\"}]".length();
  private static final int QUOTES = 2;

  @Test
  void readsBidsAndIgnoresOtherProperties() throws InterruptedException {
    var result =
        decided(
            SANDBOX,
            decideBody(
                "return { bids: [{ jobId: 7, price: 30, note: 1 }, { jobId: -1, price: -5 }],"
                    + " junk: 'x'.repeat(60000) };"));

    assertEquals(List.of(new StrategyBid(7, 30), new StrategyBid(-1, -5)), result.bids());
    assertEquals(StrategyMemory.NONE, result.memory());
  }

  @ParameterizedTest
  @ValueSource(longs = {StrategyInput.MAX_SAFE_INTEGER, -StrategyInput.MAX_SAFE_INTEGER})
  void acceptsThePriceAtTheSafeIntegerBoundary(long price) throws InterruptedException {
    var result =
        decided(SANDBOX, decideBody("return { bids: [{ jobId: 1, price: " + price + " }] };"));

    assertEquals(List.of(new StrategyBid(1, price)), result.bids());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", ", memory: undefined", ", memory: () => 1", ", memory: null"})
  void turnsAMemoryWithoutJsonTextIntoNone(String memory) throws InterruptedException {
    assertMemory(SANDBOX, "null", decideBody("return { bids: []" + memory + " };"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "return;",
        "return null;",
        "return 5;",
        "return Promise.resolve({ bids: [] });",
        "return {};",
        "return { bids: {} };",
        "return { bids: () => [] };",
        "const bids = []; bids.toJSON = () => undefined; return { bids };",
        "const bids = []; bids.toJSON = () => 5; return { bids };",
        "return { bids: [1] };",
        "return { bids: [null] };",
        "return { bids: [{ price: 1 }] };",
        "return { bids: [{ jobId: '1', price: 1 }] };",
        "return { bids: [{ jobId: 1.5, price: 1 }] };",
        "return { bids: [{ jobId: 2147483648, price: 1 }] };",
        "return { bids: [{ jobId: NaN, price: 1 }] };",
        "return { bids: [{ jobId: 1 }] };",
        "return { bids: [{ jobId: 1, price: '1' }] };",
        "return { bids: [{ jobId: 1, price: 1.5 }] };",
        "return { bids: [{ jobId: 1, price: NaN }] };",
        "return { bids: [{ jobId: 1, price: 2 ** 53 }] };",
        "return { bids: [{ jobId: 1, price: -(2 ** 53) }] };",
        "return { bids: [{ jobId: 1, price: 1e30 }] };",
        "return { bids: [{ jobId: 1n, price: 1 }] };",
        "return { bids: [], memory: 1n };",
        "const bids = []; bids.push(bids); return { bids };",
        "const memory = {}; memory.self = memory; return { bids: [], memory };"
      })
  void rejectsOutputThatIsNotPlainBidsAndMemory(String body) throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.INVALID_OUTPUT, decideBody(body));
  }

  static Stream<Arguments> errorsThrownWhileTheOutputIsRead() {
    List<String> places =
        List.of(
            "return { get bids() { %s } };",
            "return { bids: [{ get jobId() { %s }, price: 1 }] };",
            "return { bids: [], get memory() { %s } };",
            "return { bids: [], memory: { toJSON() { %s } } };");
    return places.stream()
        .flatMap(place ->
            Stream.of(
                thrown(place, "throw new Error();", StrategyFailure.EXCEPTION),
                thrown(place, "throw new TypeError();", StrategyFailure.EXCEPTION),
                thrown(place, "null.missing;", StrategyFailure.EXCEPTION),
                thrown(place, "throw new RangeError();", StrategyFailure.LIMIT_EXCEEDED)));
  }

  @ParameterizedTest
  @MethodSource("errorsThrownWhileTheOutputIsRead")
  void classifiesAnErrorOfAGetterOrToJson(String body, StrategyFailure expected)
      throws InterruptedException {
    assertFailure(SANDBOX, expected, decideBody(body));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "return { bids: [], memory: { toJSON: Symbol.prototype.valueOf } };",
        "return Object.defineProperty({}, 'bids', { get: Map.prototype.entries });"
      })
  void classifiesATypeErrorOfABuiltInGetterOrToJsonAsAnException(String body)
      throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.EXCEPTION, decideBody(body));
  }

  @Test
  void acceptsBidsTextAtTheLimit() throws InterruptedException {
    assertEquals(1, decided(SANDBOX, bidsTextOfLength(BIDS_LIMIT)).bids().size());
  }

  @Test
  void rejectsBidsTextOneCharacterOverTheLimit() throws InterruptedException {
    assertFailure(SANDBOX, StrategyFailure.LIMIT_EXCEEDED, bidsTextOfLength(BIDS_LIMIT + 1));
  }

  @Test
  void acceptsMemoryTextAtTheLimit() throws InterruptedException {
    var result = decided(SANDBOX, memoryTextOfLength(MEMORY_LIMIT));

    assertEquals(MEMORY_LIMIT, result.memory().json().length());
  }

  @Test
  void rejectsMemoryTextOneCharacterOverTheLimit() throws InterruptedException {
    assertEquals(
        new StrategyResult.Failed(StrategyFailure.LIMIT_EXCEEDED, 1),
        decide(SANDBOX, memoryTextOfLength(MEMORY_LIMIT + 1)));
  }

  @Test
  void runsASourceAtTheLengthLimit() throws InterruptedException {
    decided(SANDBOX, sourceOfLength(SOURCE_LIMIT));
  }

  @Test
  void refusesAnOversizedSourceWithoutRunningIt() throws InterruptedException {
    assertEquals(
        new StrategyResult.Failed(StrategyFailure.LIMIT_EXCEEDED, 0),
        decide(SANDBOX, sourceOfLength(SOURCE_LIMIT + 1)));
  }

  private static Arguments thrown(String place, String statement, StrategyFailure expected) {
    return Arguments.of(place.formatted(statement), expected);
  }

  private static StrategySource bidsTextOfLength(int length) {
    return decideBody(
        "return { bids: [{ jobId: 1, price: 1, p: 'a'.repeat("
            + (length - PADDED_BID_FRAME)
            + ") }] };");
  }

  private static StrategySource memoryTextOfLength(int length) {
    return decideBody("return { bids: [], memory: 'a'.repeat(" + (length - QUOTES) + ") };");
  }

  private static StrategySource sourceOfLength(int length) {
    String code = decideBody("return { bids: [] };").code() + "//";
    return new StrategySource(code + "x".repeat(length - code.length()));
  }
}
