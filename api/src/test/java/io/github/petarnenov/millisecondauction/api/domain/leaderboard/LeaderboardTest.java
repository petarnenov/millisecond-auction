package io.github.petarnenov.millisecondauction.api.domain.leaderboard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.standings.BotStanding;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The ratings that follow from duels, against values calculated by hand. */
class LeaderboardTest {

  private static final UUID FIRST_TOURNAMENT = new UUID(1, 1);
  private static final UUID SECOND_TOURNAMENT = new UUID(1, 2);
  private static final StrategyVersion ALPHA = version("alpha", 1);
  private static final StrategyVersion BETA = version("beta", 1);
  private static final StrategyVersion GAMMA = version("gamma", 1);
  private static final StrategyVersion DELTA = version("delta", 1);

  private enum Result {
    FIRST_WINS(10, false, 5, false),
    SECOND_WINS(5, false, 10, false),
    EQUAL_CREDITS(10, false, 10, false),
    BOTH_BANKRUPT(0, true, 0, true);

    private final Standings standings;

    Result(long firstCredits, boolean firstBankrupt, long secondCredits, boolean secondBankrupt) {
      standings =
          new Standings(
              List.of(
                  new BotStanding(new BotId(1), firstCredits, firstBankrupt),
                  new BotStanding(new BotId(2), secondCredits, secondBankrupt)));
    }
  }

  @Test
  void listsNothingWithoutADuel() {
    assertEquals(List.of(), Leaderboard.of(List.of()));
  }

  @Test
  void ranksTheWinnerAboveTheLoser() {
    var entries = Leaderboard.of(List.of(duel(BETA, ALPHA, Result.FIRST_WINS)));

    assertEquals(List.of("beta 1 1516", "alpha 1 1484"), ranking(entries));
  }

  @Test
  void countsAWinOfTheSecondSeat() {
    var entries = Leaderboard.of(List.of(duel(ALPHA, BETA, Result.SECOND_WINS)));

    assertEquals(List.of("beta 1 1516", "alpha 1 1484"), ranking(entries));
  }

  @ParameterizedTest
  @EnumSource(names = {"EQUAL_CREDITS", "BOTH_BANKRUPT"})
  void countsEqualCreditsAndTwoBankruptBotsAsADraw(Result draw) {
    // After a win of alpha a draw moves both ratings, so it cannot pass for a skipped duel.
    var entries =
        Leaderboard.of(List.of(duel(ALPHA, BETA, Result.FIRST_WINS), duel(ALPHA, BETA, draw)));

    assertEquals(List.of("alpha 1 1515", "beta 1 1485"), ranking(entries));
  }

  @Test
  void countsTheDuelsInTheirOrder() {
    var entries =
        Leaderboard.of(
            List.of(duel(ALPHA, BETA, Result.FIRST_WINS), duel(ALPHA, BETA, Result.SECOND_WINS)));

    assertEquals(List.of("beta 1 1501", "alpha 1 1499"), ranking(entries));
  }

  @Test
  void keepsTheUnroundedRatingBetweenTheDuels() {
    var entries =
        Leaderboard.of(
            List.of(
                duel(ALPHA, BETA, Result.FIRST_WINS),
                duel(ALPHA, BETA, Result.FIRST_WINS),
                duel(ALPHA, GAMMA, Result.FIRST_WINS)));

    // Rounding after every duel would give alpha 1546.
    assertEquals(List.of("alpha 1 1545", "gamma 1 1485", "beta 1 1469"), ranking(entries));
  }

  @Test
  void givesOneHistoryEntryForEachTournamentWithTheOldestFirst() {
    var entries = Leaderboard.of(twoTournaments());

    assertEquals(
        List.of(
            new TournamentRating(FIRST_TOURNAMENT, 1531),
            new TournamentRating(SECOND_TOURNAMENT, 1513)),
        entryOf(ALPHA, entries).history());
    assertEquals(1513, entryOf(ALPHA, entries).rating());
  }

  @Test
  void givesTheSameRatingsAndHistoryWhenCalculatedAgain() {
    assertEquals(Leaderboard.of(twoTournaments()), Leaderboard.of(twoTournaments()));
  }

  @Test
  void ordersEqualDisplayedRatingsByName() {
    // Alpha ends at 1514.53 and beta at 1515.33, and both are shown as 1515.
    var entries =
        Leaderboard.of(
            List.of(
                duel(ALPHA, GAMMA, Result.FIRST_WINS),
                duel(ALPHA, GAMMA, Result.EQUAL_CREDITS),
                duel(BETA, GAMMA, Result.FIRST_WINS)));

    assertEquals(List.of("alpha 1 1515", "beta 1 1515", "gamma 1 1470"), ranking(entries));
  }

  @Test
  void ordersVersionsOfOneStrategyWithEqualRatingsByNumber() {
    var strategyId = new UUID(2, 2);
    var older = new StrategyVersion(strategyId, ALPHA.name(), ALPHA.origin(), new UUID(3, 1), 2);
    var newer = new StrategyVersion(strategyId, ALPHA.name(), ALPHA.origin(), new UUID(3, 2), 10);

    var entries =
        Leaderboard.of(
            List.of(duel(newer, GAMMA, Result.FIRST_WINS), duel(older, DELTA, Result.FIRST_WINS)));

    assertEquals(
        List.of("alpha 2 1516", "alpha 10 1516", "delta 1 1484", "gamma 1 1484"), ranking(entries));
  }

  private static List<RatedDuel> twoTournaments() {
    return List.of(
        duel(FIRST_TOURNAMENT, ALPHA, BETA, Result.FIRST_WINS),
        duel(FIRST_TOURNAMENT, ALPHA, GAMMA, Result.FIRST_WINS),
        duel(SECOND_TOURNAMENT, ALPHA, BETA, Result.SECOND_WINS));
  }

  private static RatedDuel duel(StrategyVersion first, StrategyVersion second, Result result) {
    return duel(FIRST_TOURNAMENT, first, second, result);
  }

  private static RatedDuel duel(
      UUID tournament, StrategyVersion first, StrategyVersion second, Result result) {
    return new RatedDuel(tournament, first, second, result.standings);
  }

  private static StrategyVersion version(String name, int number) {
    return new StrategyVersion(
        UUID.randomUUID(),
        new StrategyName(name),
        StrategyOrigin.PLAYER,
        UUID.randomUUID(),
        number);
  }

  private static LeaderboardEntry entryOf(StrategyVersion version, List<LeaderboardEntry> entries) {
    return entries.stream()
        .filter(entry -> entry.version().equals(version))
        .findFirst()
        .orElseThrow();
  }

  private static List<String> ranking(List<LeaderboardEntry> entries) {
    return entries.stream()
        .map(entry ->
            entry.version().name().value()
                + " "
                + entry.version().versionNumber()
                + " "
                + entry.rating())
        .toList();
  }
}
