package io.github.petarnenov.millisecondauction.engine.match;

public record MatchFormat(int bots, int cores, int rounds, int virtualMillisPerSlice) {
  public static final MatchFormat DEFAULT = new MatchFormat(8, 4, 500, 10);

  public MatchFormat {
    if (bots < 2 || bots > 8) {
      throw new IllegalArgumentException("A match has 2 to 8 bots");
    }
    if (cores < 1) {
      throw new IllegalArgumentException("A match needs at least one core");
    }
    if (rounds < 1) {
      throw new IllegalArgumentException("A match needs at least one round");
    }
    if (virtualMillisPerSlice < 1) {
      throw new IllegalArgumentException("A slice lasts at least one virtual millisecond");
    }
  }
}
