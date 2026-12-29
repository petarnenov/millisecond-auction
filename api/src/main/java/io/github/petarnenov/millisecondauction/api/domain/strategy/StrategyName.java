package io.github.petarnenov.millisecondauction.api.domain.strategy;

/**
 * The name that identifies a strategy: 1 to 60 characters, none of them a control character or half
 * of a surrogate pair, and no Unicode space at either end. Invisible format characters are legal.
 */
public record StrategyName(String value) {

  private static final int MAX_CHARACTERS = 60;

  public StrategyName {
    if (value == null || value.isEmpty() || hasOuterBlank(value)) {
      throw new InvalidStrategyException("a name is not blank and has no outer blank");
    }
    if (value.codePointCount(0, value.length()) > MAX_CHARACTERS) {
      throw new InvalidStrategyException("a name is too long");
    }
    if (value.codePoints().anyMatch(StrategyName::isUnprintable)) {
      throw new InvalidStrategyException("a name has a character that cannot be kept");
    }
  }

  private static boolean hasOuterBlank(String value) {
    return Character.isSpaceChar(value.codePointAt(0))
        || Character.isSpaceChar(value.codePointBefore(value.length()));
  }

  private static boolean isUnprintable(int codePoint) {
    return Character.isISOControl(codePoint) || Character.getType(codePoint) == Character.SURROGATE;
  }
}
