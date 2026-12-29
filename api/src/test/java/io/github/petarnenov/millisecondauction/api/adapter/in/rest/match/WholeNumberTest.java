package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.micronaut.json.tree.JsonNode;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;

class WholeNumberTest {

  static final List<JsonNode> WHOLE =
      List.of(
          JsonNode.createNumberNode(5),
          JsonNode.createNumberNode(5L),
          JsonNode.createNumberNode(BigInteger.valueOf(5)));

  static final List<JsonNode> REFUSED =
      Stream.of(
              JsonNode.createNumberNode(BigInteger.ONE.shiftLeft(63)),
              JsonNode.createNumberNode(new BigDecimal("5")),
              JsonNode.createNumberNode(5.0),
              JsonNode.createStringNode("5"),
              JsonNode.createBooleanNode(true),
              JsonNode.nullNode())
          .toList();

  @ParameterizedTest
  @FieldSource("WHOLE")
  void readsAWholeNumber(JsonNode node) {
    assertEquals(5, WholeNumber.of(node));
  }

  @ParameterizedTest
  @FieldSource("REFUSED")
  void refusesEverythingElse(JsonNode node) {
    assertThrows(InvalidMatchException.class, () -> WholeNumber.of(node));
  }

  @Test
  void refusesAMissingNumber() {
    assertThrows(InvalidMatchException.class, () -> WholeNumber.of(null));
  }
}
