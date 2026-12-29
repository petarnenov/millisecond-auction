package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Elo with a start of 1500 and a factor of 32, against values calculated by hand. */
class EloTest {

  private static final double PRECISION = 0.0001;

  @ParameterizedTest
  @CsvSource({
    "1500, 1500, 1, 1516, 1484",
    "1500, 1500, 0, 1484, 1516",
    "1500, 1500, 0.5, 1500, 1500",
    "1516, 1484, 0.5, 1514.5305, 1485.4695",
    "1516, 1484, 0, 1498.5305, 1501.4695",
    "1516, 1484, 1, 1530.5305, 1469.4695"
  })
  void movesBothRatingsByWhatTheResultDiffersFromTheExpectation(
      double first, double second, double firstScore, double firstAfter, double secondAfter) {
    var after = Elo.after(new Elo.Ratings(first, second), firstScore);

    assertEquals(firstAfter, after.first(), PRECISION);
    assertEquals(secondAfter, after.second(), PRECISION);
  }
}
