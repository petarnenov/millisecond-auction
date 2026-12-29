package io.github.petarnenov.millisecondauction.api.domain.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class StrategyNameTest {

  // One character of two UTF-16 units, so that a count of units would differ.
  private static final String SUPPLEMENTARY = Character.toString(0x1D11E);

  private static final String NO_BREAK_SPACE = Character.toString(0x00A0);
  private static final String ZERO_WIDTH_SPACE = Character.toString(0x200B);

  static Stream<String> usableNames() {
    return Stream.of(
        "a",
        "two words",
        "n".repeat(60),
        SUPPLEMENTARY.repeat(60),
        "a" + NO_BREAK_SPACE + "b",
        "a" + ZERO_WIDTH_SPACE + "b");
  }

  @ParameterizedTest
  @MethodSource("usableNames")
  void keepsAUsableName(String name) {
    assertEquals(name, new StrategyName(name).value());
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "   ", " lead", "trail ", "two\nlines", "a\tb"})
  void refusesABlankPaddedOrControlName(String name) {
    assertThrows(InvalidStrategyException.class, () -> new StrategyName(name));
  }

  static Stream<String> namesWithAnOuterNoBreakSpace() {
    var padded =
        IntStream.of(0x00A0, 0x2007, 0x202F)
            .mapToObj(Character::toString)
            .flatMap(space -> Stream.of(space + "lead", "trail" + space));
    return Stream.concat(Stream.of(NO_BREAK_SPACE), padded);
  }

  @ParameterizedTest
  @MethodSource("namesWithAnOuterNoBreakSpace")
  void refusesAnOuterOrSoleNoBreakSpace(String name) {
    assertThrows(InvalidStrategyException.class, () -> new StrategyName(name));
  }

  static Stream<String> unkeepableNames() {
    return Stream.of(
        "n".repeat(61),
        SUPPLEMENTARY.repeat(61),
        "a" + (char) 0 + "b",
        "a" + (char) 0xD800 + "b",
        "a" + (char) 0xDC00);
  }

  @ParameterizedTest
  @MethodSource("unkeepableNames")
  void refusesANameThatIsTooLongOrCannotBeKept(String name) {
    assertThrows(InvalidStrategyException.class, () -> new StrategyName(name));
  }
}
