package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class RequestCodecTest {

  // Version, two longs and four ints of limits.
  private static final int SOURCE_LENGTH_OFFSET = 1 + 2 * Long.BYTES + 4 * Integer.BYTES;
  private static final String CODE = "code";
  // Round, credits and cores stand between the source and the job count.
  private static final int ROUND_OFFSET =
      SOURCE_LENGTH_OFFSET + Integer.BYTES + CODE.length() * Character.BYTES;
  private static final int JOB_COUNT_OFFSET = ROUND_OFFSET + 2 * Integer.BYTES + Long.BYTES;
  private static final int MAX_JOBS = 100_000;
  private static final StrategyLimits SMALL = new StrategyLimits(10, 20, 30, 4, 40, 6);

  static Stream<DecisionRequest> requests() {
    String loneSurrogates = "a" + (char) 0xD800 + "b" + (char) 0xDC00;
    return Stream.of(
        request(CODE, List.of(), OptionalLong.empty(), "null", StrategyLimits.DEFAULT),
        request(
            loneSurrogates,
            List.of(new StrategyJob(1, 2, 3, 4), new StrategyJob(5, 0, 6, 7)),
            OptionalLong.of(StrategyInput.MAX_SAFE_INTEGER),
            "[\"" + loneSurrogates + "\"]",
            StrategyLimits.DEFAULT),
        request("", List.of(), OptionalLong.of(0), "[1,22]", SMALL),
        request(
            CODE, List.of(), OptionalLong.empty(), "null", new StrategyLimits(1, 1, 1, 4, 1, 1)),
        request(
            CODE,
            Collections.nCopies(MAX_JOBS, new StrategyJob(1, 1, 1, 1)),
            OptionalLong.empty(),
            "null",
            StrategyLimits.DEFAULT));
  }

  @ParameterizedTest
  @MethodSource("requests")
  void readsWhatItWrote(DecisionRequest request) throws IOException {
    byte[] message = bytes(request);

    assertEquals(request, read(message));
  }

  static Stream<StrategyLimits> limitsAboveTheCeiling() {
    return Stream.of(
        new StrategyLimits(100_001, 268_435_456, 1_000, 65_536, 16_384, 4_096),
        new StrategyLimits(100_000, 268_435_457, 1_000, 65_536, 16_384, 4_096),
        new StrategyLimits(100_000, 268_435_456, 1_001, 65_536, 16_384, 4_096),
        new StrategyLimits(100_000, 268_435_456, 1_000, 65_537, 16_384, 4_096),
        new StrategyLimits(100_000, 268_435_456, 1_000, Integer.MAX_VALUE, 16_384, 4_096),
        new StrategyLimits(100_000, 268_435_456, 1_000, 65_536, 16_385, 4_096),
        new StrategyLimits(100_000, 268_435_456, 1_000, 65_536, 16_384, 4_097));
  }

  // No text follows its declared length, so a reader that reads the text runs out of bytes.
  @ParameterizedTest
  @MethodSource("limitsAboveTheCeiling")
  void refusesLimitsAboveTheCeilingBeforeItReadsAText(StrategyLimits limits) throws IOException {
    byte[] written = bytes(request("", List.of(), OptionalLong.empty(), "null", limits));
    byte[] message =
        MessageBytes.withInt(
            Arrays.copyOf(written, SOURCE_LENGTH_OFFSET + Integer.BYTES),
            SOURCE_LENGTH_OFFSET,
            limits.sourceLength());

    assertThrows(MalformedMessageException.class, () -> read(message));
  }

  @Test
  void acceptsLimitsOfExactlyTheGivenCeiling() throws IOException {
    var request = request(CODE, List.of(), OptionalLong.empty(), "[1,22]", SMALL);

    assertEquals(request, RequestCodec.read(MessageBytes.input(bytes(request)), SMALL));
  }

  @Test
  void refusesLimitsAboveTheGivenCeiling() throws IOException {
    byte[] message = bytes(plain());

    assertThrows(
        MalformedMessageException.class,
        () -> RequestCodec.read(MessageBytes.input(message), SMALL));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 3})
  void refusesAnUnknownVersion(int version) throws IOException {
    byte[] message = bytes(plain());
    message[0] = (byte) version;

    assertThrows(MalformedMessageException.class, () -> read(message));
  }

  @Test
  void refusesEveryTruncation() throws IOException {
    byte[] message = bytes(plain());

    for (int length = 0; length < message.length; length++) {
      byte[] truncated = Arrays.copyOf(message, length);
      assertThrows(EOFException.class, () -> read(truncated), "length " + length);
    }
  }

  static Stream<DecisionRequest> textsOverTheirLimit() {
    return Stream.of(
        request("12345", List.of(), OptionalLong.empty(), "null", SMALL),
        request(CODE, List.of(), OptionalLong.empty(), "1234567", SMALL));
  }

  @ParameterizedTest
  @MethodSource("textsOverTheirLimit")
  void refusesATextOverItsLimit(DecisionRequest request) throws IOException {
    byte[] message = bytes(request);

    assertThrows(MalformedMessageException.class, () -> read(message));
  }

  @Test
  void refusesANegativeTextLength() throws IOException {
    byte[] message = MessageBytes.withInt(bytes(plain()), SOURCE_LENGTH_OFFSET, -1);

    assertThrows(MalformedMessageException.class, () -> read(message));
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, MAX_JOBS + 1, Integer.MAX_VALUE})
  void refusesAJobCountOutOfRange(int count) throws IOException {
    byte[] message = MessageBytes.withInt(bytes(plain()), JOB_COUNT_OFFSET, count);

    assertThrows(MalformedMessageException.class, () -> read(message));
  }

  @Test
  void refusesAnIllegalValueAsAMalformedMessage() throws IOException {
    byte[] message = MessageBytes.withInt(bytes(plain()), ROUND_OFFSET, 0);

    assertThrows(MalformedMessageException.class, () -> read(message));
  }

  private static DecisionRequest plain() {
    return request(CODE, List.of(), OptionalLong.empty(), "null", StrategyLimits.DEFAULT);
  }

  private static DecisionRequest request(
      String code,
      List<StrategyJob> jobs,
      OptionalLong price,
      String memory,
      StrategyLimits limits) {
    var input = new StrategyInput(3, 100, 2, jobs, price, new StrategyMemory(memory));
    return new DecisionRequest(new StrategySource(code), input, limits);
  }

  private static byte[] bytes(DecisionRequest request) throws IOException {
    return MessageBytes.of(out -> RequestCodec.write(request, out));
  }

  private static DecisionRequest read(byte[] message) throws IOException {
    return RequestCodec.read(MessageBytes.input(message), StrategyLimits.DEFAULT);
  }
}
