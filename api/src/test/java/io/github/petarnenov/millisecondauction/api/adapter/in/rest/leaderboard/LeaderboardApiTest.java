package io.github.petarnenov.millisecondauction.api.adapter.in.rest.leaderboard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament.TournamentClient;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament.StoredTournaments;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament.StoredTournaments.Duel;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament.StoredTournaments.Result;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The leaderboard of stored results, and how it answers a tournament. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class LeaderboardApiTest {

  private static TestDatabase database;
  private static TestApi api;
  private static TournamentClient client;
  private static MatchClient matches;
  private static StoredTournaments tournaments;
  private static String greedy;
  private static String sniper;
  private static String miser;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    client = new TournamentClient(api);
    matches = new MatchClient(api);
    tournaments = new StoredTournaments(database);
    greedy = matches.versionOf("Greedy");
    sniper = matches.versionOf("Sniper");
    miser = matches.versionOf("Miser");
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @BeforeEach
  void forgetTheTournaments() throws SQLException {
    tournaments.clear();
  }

  @Test
  void isEmptyWithoutATournament() {
    assertEquals(List.of(), client.leaderboard());
  }

  @Test
  void answersEveryFieldOfARatedVersion() throws SQLException {
    var stored = tournaments.add(new Duel(greedy, sniper, Result.FIRST_WINS));

    var first = client.leaderboard().getFirst();

    var house =
        api.objects(api.get("/api/strategies")).stream()
            .filter(strategy -> strategy.get("versionId").equals(greedy))
            .findFirst()
            .orElseThrow();
    assertEquals(
        Map.of(
            "strategyId",
            house.get("strategyId"),
            "name",
            "Greedy",
            "origin",
            "HOUSE",
            "versionId",
            greedy,
            "versionNumber",
            house.get("versionNumber"),
            "rating",
            1516,
            "history",
            List.of(Map.of("tournamentId", stored.tournamentId(), "rating", 1516))),
        first);
  }

  @Test
  void countsTheMatchesOfATournamentInTheOrderOfPlay() throws SQLException {
    tournaments.add(
        new Duel(greedy, sniper, Result.FIRST_WINS), new Duel(greedy, sniper, Result.SECOND_WINS));

    assertEquals(List.of("Sniper 1501", "Greedy 1499"), ranking());
  }

  @ParameterizedTest
  @EnumSource(names = {"EQUAL_CREDITS", "BOTH_BANKRUPT"})
  void countsEqualCreditsAndTwoBankruptBotsAsADraw(Result draw) throws SQLException {
    tournaments.add(new Duel(greedy, sniper, Result.FIRST_WINS), new Duel(greedy, sniper, draw));

    assertEquals(List.of("Greedy 1515", "Sniper 1485"), ranking());
  }

  @Test
  void skipsAVoidMatchAndLeavesOutAVersionWithOnlyVoidMatches() throws SQLException {
    var stored =
        tournaments.add(
            new Duel(greedy, sniper, Result.VOID),
            new Duel(greedy, sniper, Result.FIRST_WINS),
            new Duel(miser, greedy, Result.VOID));

    assertEquals(List.of("Greedy 1516", "Sniper 1484"), ranking());
    assertEquals(
        List.of(List.of(history(stored, 1516)), List.of(history(stored, 1484))),
        TournamentClient.each(client.leaderboard(), "history"));
  }

  @Test
  void doesNotCountATournamentWithARunningMatch() throws SQLException {
    tournaments.add(
        new Duel(greedy, sniper, Result.FIRST_WINS), new Duel(greedy, miser, Result.RUNNING));

    assertEquals(List.of(), client.leaderboard());
  }

  @Test
  void ratesByTheNumberOfTheTournamentWhenTheLowerOneEndsLater() throws SQLException {
    var lower = tournaments.add(new Duel(greedy, sniper, Result.RUNNING));
    var higher = tournaments.add(new Duel(greedy, sniper, Result.SECOND_WINS));
    assertEquals(List.of("Sniper 1516", "Greedy 1484"), ranking());

    tournaments.end(lower.matchIds().getFirst(), Result.FIRST_WINS);

    assertEquals(List.of("Sniper 1501", "Greedy 1499"), ranking());
    assertEquals(
        List.of(history(lower, 1484), history(higher, 1501)),
        client.leaderboard().getFirst().get("history"));
  }

  @Test
  void ordersEqualDisplayedRatingsByName() throws SQLException {
    var beta = saved("beta");
    var alpha = saved("alpha");
    // Alpha ends at 1514.53 and beta at 1515.33, and both are shown as 1515.
    tournaments.add(
        new Duel(alpha, miser, Result.FIRST_WINS),
        new Duel(alpha, miser, Result.EQUAL_CREDITS),
        new Duel(beta, miser, Result.FIRST_WINS));

    assertEquals(List.of("alpha 1515", "beta 1515", "Miser 1470"), ranking());
  }

  @Test
  void ordersVersionsOfOneStrategyWithEqualRatingsByNumber() throws SQLException {
    var older = saved("twice");
    var newer = saved("twice");
    tournaments.add(
        new Duel(newer, miser, Result.FIRST_WINS), new Duel(older, sniper, Result.FIRST_WINS));

    var first = client.leaderboard().subList(0, 2);

    assertEquals(List.of(older, newer), TournamentClient.each(first, "versionId"));
    assertEquals(List.of("PLAYER", "PLAYER"), TournamentClient.each(first, "origin"));
  }

  @Test
  void isNotChangedByAPracticeMatch() throws SQLException {
    tournaments.add(new Duel(greedy, sniper, Result.FIRST_WINS));
    var before = client.leaderboard();

    var matchId = matches.start(List.of(miser, greedy), 3, Fee.NONE);
    assertEquals("FINISHED", matches.awaitEnd(matchId).get("status"));

    assertEquals(before, client.leaderboard());
  }

  @Test
  void answersTheSameAfterARestartOfTheApi() throws SQLException {
    tournaments.add(
        new Duel(greedy, sniper, Result.FIRST_WINS), new Duel(greedy, miser, Result.EQUAL_CREDITS));
    tournaments.add(new Duel(sniper, miser, Result.SECOND_WINS));
    var before = client.requestLeaderboard().body();
    assertEquals(before, client.requestLeaderboard().body());

    try (var restarted = TestApi.start(database)) {
      assertEquals(before, new TournamentClient(restarted).requestLeaderboard().body());
    }
  }

  private static String saved(String name) {
    var response = api.save(name, "export function decide() { return { bids: [] }; }");
    assertEquals(201, response.statusCode(), response.body());
    return (String) api.object(response).get("versionId");
  }

  private static Map<String, Object> history(StoredTournaments.Stored tournament, int rating) {
    return Map.of("tournamentId", tournament.tournamentId(), "rating", rating);
  }

  private static List<String> ranking() {
    return client.leaderboard().stream()
        .map(entry -> entry.get("name") + " " + entry.get("rating"))
        .toList();
  }
}
