package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament.StoredTournaments;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament.StoredTournaments.Duel;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament.StoredTournaments.Result;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** How a stored tournament is answered, for every way a match can stand. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class StoredTournamentApiTest {

  private static TestDatabase database;
  private static TestApi api;
  private static TournamentClient client;
  private static StoredTournaments tournaments;
  private static String greedy;
  private static String sniper;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    client = new TournamentClient(api);
    tournaments = new StoredTournaments(database);
    var matches = new MatchClient(api);
    greedy = matches.versionOf("Greedy");
    sniper = matches.versionOf("Sniper");
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @Test
  void answersTheVersionsWithTheMostCreditsAsTheWinners() throws SQLException {
    var stored =
        tournaments.add(
            new Duel(greedy, sniper, Result.FIRST_WINS),
            new Duel(greedy, sniper, Result.SECOND_WINS),
            new Duel(greedy, sniper, Result.EQUAL_CREDITS));

    var report = client.report(stored.tournamentId());

    var played = TournamentClient.matchesOf(report);
    assertEquals(stored.matchIds(), TournamentClient.each(played, "matchId"));
    assertEquals(
        List.of(List.of(greedy), List.of(sniper), List.of(greedy, sniper)),
        TournamentClient.each(played, "winners"));
  }

  @ParameterizedTest
  @EnumSource(names = {"BOTH_BANKRUPT", "VOID", "RUNNING"})
  void answersAnEmptyListOfWinnersWhenNobodyWon(Result result) throws SQLException {
    var stored = tournaments.add(new Duel(greedy, sniper, result));

    var played = TournamentClient.matchesOf(client.report(stored.tournamentId()));

    assertEquals(List.of(), played.getFirst().get("winners"));
  }

  @Test
  void isFinishedWhenNoMatchRunsEvenWithoutAResult() throws SQLException {
    var stored =
        tournaments.add(
            new Duel(greedy, sniper, Result.FIRST_WINS), new Duel(greedy, sniper, Result.VOID));

    assertEquals("FINISHED", client.report(stored.tournamentId()).get("status"));
  }

  @Test
  void isRunningWhileOneOfItsMatchesRuns() throws SQLException {
    var stored =
        tournaments.add(
            new Duel(greedy, sniper, Result.FIRST_WINS), new Duel(greedy, sniper, Result.RUNNING));

    var report = client.report(stored.tournamentId());

    assertEquals("RUNNING", report.get("status"));
    assertEquals(
        List.of("FINISHED", "RUNNING"),
        TournamentClient.each(TournamentClient.matchesOf(report), "status"));
  }
}
