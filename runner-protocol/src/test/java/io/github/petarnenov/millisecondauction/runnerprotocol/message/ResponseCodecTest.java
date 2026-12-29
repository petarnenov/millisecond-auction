package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyBid;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ResponseCodecTest {

  private static final int VERSION = 2;
  private static final int DECIDED = 1;
  private static final int FAILED = 2;
  private static final StrategyLimits LIMITS = new StrategyLimits(100, 1, 1, 1, 3, 8);

  static Stream<StrategyResult> results() {
    var extremes =
        List.of(
            new StrategyBid(0, Long.MIN_VALUE),
            new StrategyBid(-1, Long.MAX_VALUE),
            new StrategyBid(Integer.MAX_VALUE, -1));
    var loneSurrogate = new StrategyMemory("[\"" + (char) 0xD800 + "\"]");
    return Stream.of(
        new StrategyResult.Decided(List.of(), StrategyMemory.NONE, 0),
        new StrategyResult.Decided(extremes, loneSurrogate, 100),
        new StrategyResult.Failed(StrategyFailure.INVALID_OUTPUT, 0),
        new StrategyResult.Failed(StrategyFailure.EXCEPTION, 1),
        new StrategyResult.Failed(StrategyFailure.LIMIT_EXCEEDED, 100),
        new StrategyResult.Failed(StrategyFailure.SYNTAX_ERROR, 0),
        new StrategyResult.Failed(StrategyFailure.MISSING_DECIDE, 2));
  }

  @ParameterizedTest
  @MethodSource("results")
  void readsWhatItWrote(StrategyResult result) throws IOException {
    assertEquals(result, read(bytes(result), LIMITS));
  }

  @ParameterizedTest
  @CsvSource({
    "INVALID_OUTPUT,1",
    "EXCEPTION,2",
    "LIMIT_EXCEEDED,3",
    "SYNTAX_ERROR,4",
    "MISSING_DECIDE,5"
  })
  void keepsTheWireNumberOfEveryReason(StrategyFailure reason, byte number) throws IOException {
    byte[] message = bytes(new StrategyResult.Failed(reason, 5));

    assertArrayEquals(new byte[] {VERSION, FAILED, number, 0, 0, 0, 0, 0, 0, 0, 5}, message);
  }

  @Test
  void acceptsTheEmptyMemoryUnderAnyLimit() throws IOException {
    var tiny = new StrategyLimits(1, 1, 1, 1, 1, 1);
    var result = new StrategyResult.Decided(List.of(), StrategyMemory.NONE, 1);

    assertEquals(result, read(bytes(result), tiny));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 3})
  void refusesAnUnknownVersion(int version) throws IOException {
    byte[] message = bytes(new StrategyResult.Failed(StrategyFailure.EXCEPTION, 1));
    message[0] = (byte) version;

    assertMalformed(message);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 3, -1})
  void refusesAnUnknownKind(int kind) throws IOException {
    assertMalformed(
        MessageBytes.of(out -> {
          out.writeByte(VERSION);
          out.writeByte(kind);
          out.writeByte(1);
          out.writeLong(1);
        }));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 6, -1})
  void refusesAnUnknownReason(int reason) throws IOException {
    assertMalformed(
        MessageBytes.of(out -> {
          out.writeByte(VERSION);
          out.writeByte(FAILED);
          out.writeByte(reason);
          out.writeLong(1);
        }));
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 4, Integer.MAX_VALUE})
  void refusesABidCountOutOfRange(int count) throws IOException {
    assertMalformed(
        MessageBytes.of(out -> {
          out.writeByte(VERSION);
          out.writeByte(DECIDED);
          out.writeInt(count);
        }));
  }

  static Stream<StrategyResult> valuesOverTheirLimit() {
    var bids = Collections.nCopies(4, new StrategyBid(1, 1));
    return Stream.of(
        new StrategyResult.Decided(bids, StrategyMemory.NONE, 1),
        new StrategyResult.Decided(List.of(), new StrategyMemory("123456789"), 1),
        new StrategyResult.Decided(List.of(), StrategyMemory.NONE, 101),
        new StrategyResult.Failed(StrategyFailure.EXCEPTION, 101));
  }

  @ParameterizedTest
  @MethodSource("valuesOverTheirLimit")
  void refusesAValueOverTheLimitsOfTheRequest(StrategyResult result) throws IOException {
    assertMalformed(bytes(result));
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 9})
  void refusesAMemoryLengthOutOfRange(int length) throws IOException {
    assertMalformed(
        MessageBytes.of(out -> {
          out.writeByte(VERSION);
          out.writeByte(DECIDED);
          out.writeInt(0);
          out.writeInt(length);
        }));
  }

  @Test
  void refusesANegativeStatementCount() throws IOException {
    assertMalformed(
        MessageBytes.of(out -> {
          out.writeByte(VERSION);
          out.writeByte(FAILED);
          out.writeByte(1);
          out.writeLong(-1);
        }));
  }

  @Test
  void refusesEveryTruncation() throws IOException {
    var bids = List.of(new StrategyBid(1, 2));
    byte[] message = bytes(new StrategyResult.Decided(bids, StrategyMemory.NONE, 1));

    for (int length = 0; length < message.length; length++) {
      byte[] truncated = Arrays.copyOf(message, length);
      assertThrows(EOFException.class, () -> read(truncated, LIMITS), "length " + length);
    }
  }

  private static void assertMalformed(byte[] message) {
    assertThrows(MalformedMessageException.class, () -> read(message, LIMITS));
  }

  private static byte[] bytes(StrategyResult result) throws IOException {
    return MessageBytes.of(out -> ResponseCodec.write(result, out));
  }

  private static StrategyResult read(byte[] message, StrategyLimits limits) throws IOException {
    return ResponseCodec.read(MessageBytes.input(message), limits);
  }
}
