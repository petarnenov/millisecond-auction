package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.micronaut.json.tree.JsonNode;
import java.math.BigInteger;

/**
 * Reads a number of a request from its JSON node, because binding to a long would turn a text or a
 * fraction into one.
 */
public final class WholeNumber {

  private WholeNumber() {}

  public static long of(JsonNode node) {
    if (node == null || !node.isNumber()) {
      throw new InvalidMatchException("a number is missing");
    }
    return switch (node.getNumberValue()) {
      case Integer small -> small;
      case Long whole -> whole;
      case BigInteger large when large.bitLength() < Long.SIZE -> large.longValue();
      default -> throw new InvalidMatchException("a number is not a whole number in range");
    };
  }
}
