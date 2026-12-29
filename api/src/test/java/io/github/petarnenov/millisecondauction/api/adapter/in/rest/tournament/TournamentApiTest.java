package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Tournaments of the house bots, started and read back through HTTP. */
@Timeout(value = 5, unit = TimeUnit.MINUTES)
class TournamentApiTest {

  private static final long SEED = 42;
  private static final Fee FEE = new Fee(1, 50);

  private static TestDatabase database;
  private static TestApi api;
  private static MatchClient matches;
  private static TournamentClient client;
  private static List<String> versions;
  private static String tournamentId;
  private static Map<String, Object> report;

  @BeforeAll
  static void playATournament() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    matches = new MatchClient(api);
    client = new TournamentClient(api);
    // Reversed, so that the order of the request differs from the order of the house bots.
    versions = matches.houseVersions().subList(0, 3).reversed();
    tournamentId = client.start(versions, SEED, FEE);
    report = client.awaitEnd(tournamentId);
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @Test
  void answersEveryChoiceAndEveryMatchOfTheTournament() {
    var expected =
        Map.of(
            "tournamentId",
            tournamentId,
            "status",
            "FINISHED",
            "strategyVersionIds",
            versions,
            "seed",
            42,
            "thinkingFee",
            Map.of("credits", 1, "instructions", 50),
            "matches",
            List.of(
                expectedMatch(0, 6553311140495313L, versions.get(1), versions.get(2)),
                expectedMatch(1, 6153930008529080L, versions.get(0), versions.get(1)),
                expectedMatch(2, 2780697596929399L, versions.get(0), versions.get(2))));

    assertEquals(expected, report);
  }

  @Test
  void storesEveryMatchWithItsSeedSeatsAndFee() throws SQLException {
    var stored =
        database.column(
            "SELECT concat_ws(' ', t.position, m.seed, m.fee_credits, m.fee_instructions,"
                + " a.strategy_version_id, b.strategy_version_id)"
                + " FROM tournament_matches t JOIN matches m ON m.id = t.match_id"
                + " JOIN match_seats a ON a.match_id = m.id AND a.seat = 1"
                + " JOIN match_seats b ON b.match_id = m.id AND b.seat = 2"
                + " WHERE t.tournament_id = ?::uuid ORDER BY t.position",
            tournamentId);

    assertEquals(
        List.of(
            "1 6553311140495313 1 50 " + versions.get(1) + " " + versions.get(2),
            "2 6153930008529080 1 50 " + versions.get(0) + " " + versions.get(1),
            "3 2780697596929399 1 50 " + versions.get(0) + " " + versions.get(2)),
        stored);
  }

  @Test
  void repeatsSeedsWinnersAndEventLogsFromTheAnsweredInput() {
    var input =
        api.json(
            Map.of(
                "strategyVersionIds", report.get("strategyVersionIds"),
                "seed", report.get("seed"),
                "thinkingFee", report.get("thinkingFee")));

    var response = client.post(input);
    assertEquals(201, response.statusCode(), response.body());
    var repeated = client.awaitEnd((String) api.object(response).get("tournamentId"));

    var first = TournamentClient.matchesOf(report);
    var second = TournamentClient.matchesOf(repeated);
    for (var field : List.of("seed", "strategyVersionIds", "winners", "status")) {
      assertEquals(
          TournamentClient.each(first, field), TournamentClient.each(second, field), field);
    }
    for (int match = 0; match < first.size(); match++) {
      assertEquals(logWithoutItsId(first.get(match)), logWithoutItsId(second.get(match)));
    }
  }

  @Test
  void schedulesEveryPairOfEightParticipantsAndEndsEveryMatch() {
    var eight = new ArrayList<>(matches.houseVersions());
    for (var name : List.of("fifth", "sixth", "seventh", "eighth")) {
      eight.add(client.saved(name, "/strategies/match/counter.js"));
    }
    // This fee takes every credit in the first round, which keeps 28 matches short.
    var id = client.start(eight, SEED, new Fee(1_000_000, 1));

    var played = TournamentClient.matchesOf(client.awaitEnd(id));

    assertEquals(28, played.size());
    assertEquals(
        28,
        TournamentClient.each(played, "strategyVersionIds").stream()
            .map(seats -> new HashSet<>((List<?>) seats))
            .distinct()
            .count());
    assertEquals(
        List.of("FINISHED"), TournamentClient.each(played, "status").stream().distinct().toList());
    var ratings = TournamentClient.each(client.leaderboard(), "versionId");
    assertTrue(ratings.containsAll(eight), ratings.toString());
  }

  private static Map<String, Object> expectedMatch(
      int index, long seed, String first, String second) {
    var matchId = (String) TournamentClient.matchesOf(report).get(index).get("matchId");
    return Map.of(
        "matchId",
        matchId,
        "status",
        "FINISHED",
        "seed",
        seed,
        "strategyVersionIds",
        List.of(first, second),
        "winners",
        winnersOf(matchId));
  }

  /** The versions with the most credits among the solvent bots, from the match itself. */
  @SuppressWarnings("unchecked")
  private static List<Object> winnersOf(String matchId) {
    var standings = (List<Map<String, Object>>) matches.awaitEnd(matchId).get("standings");
    var solvent = standings.stream().filter(place -> !(boolean) place.get("bankrupt")).toList();
    long most = solvent.stream().mapToLong(place -> credits(place)).max().orElse(Long.MIN_VALUE);
    return solvent.stream()
        .filter(place -> credits(place) == most)
        .sorted(Comparator.comparingInt(place -> (int) place.get("seat")))
        .map(place -> place.get("strategyVersionId"))
        .toList();
  }

  private static long credits(Map<String, Object> place) {
    return ((Number) place.get("credits")).longValue();
  }

  private static List<String> logWithoutItsId(Map<String, Object> match) {
    var matchId = (String) match.get("matchId");
    return matches.lines(matchId, "").stream().map(line -> line.replace(matchId, "match")).toList();
  }
}
