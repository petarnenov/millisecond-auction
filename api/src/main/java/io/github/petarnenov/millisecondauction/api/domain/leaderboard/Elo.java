package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

/** The Elo rating of a duel between two versions. */
final class Elo {

  static final double START = 1500;
  private static final double FACTOR = 32;
  private static final double SCALE = 400;

  /** The ratings of the two sides of a duel. */
  record Ratings(double first, double second) {}

  private Elo() {}

  /** The score of the first side is 1 for a win, 0.5 for a draw and 0 for a loss. */
  static Ratings after(Ratings before, double firstScore) {
    // StrictMath gives the same bits on every machine.
    double expected = 1 / (1 + StrictMath.pow(10, (before.second() - before.first()) / SCALE));
    double gain = FACTOR * (firstScore - expected);
    return new Ratings(before.first() + gain, before.second() - gain);
  }
}
