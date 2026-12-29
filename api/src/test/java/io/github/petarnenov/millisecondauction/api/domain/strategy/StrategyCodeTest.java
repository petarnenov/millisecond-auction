package io.github.petarnenov.millisecondauction.api.domain.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;

class StrategyCodeTest {

  static Stream<String> unstorableCode() {
    return Stream.of(
        "a" + (char) 0 + "b", "a" + (char) 0xD800 + "b", "a" + (char) 0xDC00, "" + (char) 0xD800);
  }

  @ParameterizedTest
  @NullSource
  @MethodSource("unstorableCode")
  void refusesCodeThatCannotBeStoredUnchanged(String code) {
    assertThrows(InvalidStrategyException.class, () -> new StrategyCode(code));
  }

  @Test
  void keepsEveryOtherText() {
    var code = "a\r\n\tb " + Character.toString(0x1D11E);

    assertEquals(code, new StrategyCode(code).source().code());
  }

  @Test
  void exceedsTheSourceLimitFromOneCharacterAboveIt() {
    assertFalse(new StrategyCode("x".repeat(65_536)).exceedsSourceLimit());
    assertTrue(new StrategyCode("x".repeat(65_537)).exceedsSourceLimit());
  }
}
