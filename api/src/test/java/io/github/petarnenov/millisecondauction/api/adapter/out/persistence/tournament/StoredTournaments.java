package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament;

import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/**
 * Tournaments written straight into the tables, so that a test chooses every result and the moment
 * at which a match ends. The number of a tournament follows the order in which they are added.
 */
public final class StoredTournaments {

  /** How a match stands; the credits and the bankruptcies are those of seat 1 and seat 2. */
  public enum Result {
    FIRST_WINS("FINISHED", "10, false", "5, false"),
    SECOND_WINS("FINISHED", "5, false", "10, false"),
    EQUAL_CREDITS("FINISHED", "10, false", "10, false"),
    BOTH_BANKRUPT("FINISHED", "0, true", "0, true"),
    RUNNING("RUNNING", "NULL, NULL", "NULL, NULL"),
    VOID("VOID", "NULL, NULL", "NULL, NULL");

    private final String status;
    private final String firstSeat;
    private final String secondSeat;

    Result(String status, String firstSeat, String secondSeat) {
      this.status = status;
      this.firstSeat = firstSeat;
      this.secondSeat = secondSeat;
    }
  }

  /** A match between two strategy versions; the first one has seat 1. */
  public record Duel(String first, String second, Result result) {}

  /** The IDs of a stored tournament and of its matches in the order of play. */
  public record Stored(String tournamentId, List<String> matchIds) {}

  private final TestDatabase database;

  public StoredTournaments(TestDatabase database) {
    this.database = database;
  }

  public Stored add(Duel... duels) throws SQLException {
    var tournamentId = UUID.randomUUID().toString();
    database.execute(
        "INSERT INTO tournaments (id, seed, fee_credits, fee_instructions) VALUES ('"
            + tournamentId
            + "', 1, 0, 1)");
    addParticipants(tournamentId, duels);
    var matchIds = new ArrayList<String>();
    for (Duel duel : duels) {
      matchIds.add(addMatch(duel));
    }
    // The last position first, so that the order of the rows is not the order of play.
    for (int position = duels.length; position > 0; position--) {
      database.execute(
          "INSERT INTO tournament_matches (tournament_id, position, match_id) VALUES ('"
              + tournamentId
              + "', "
              + position
              + ", '"
              + matchIds.get(position - 1)
              + "')");
    }
    return new Stored(tournamentId, List.copyOf(matchIds));
  }

  /** Gives a running match its result, as the end of a match does. */
  public void end(String matchId, Result result) throws SQLException {
    database.execute(
        "UPDATE matches SET status = '" + result.status + "' WHERE id = '" + matchId + "'");
    endSeat(matchId, 1, result.firstSeat);
    endSeat(matchId, 2, result.secondSeat);
  }

  /** Forgets every tournament; their matches stay. */
  public void clear() throws SQLException {
    database.execute("TRUNCATE tournaments CASCADE");
  }

  private void addParticipants(String tournamentId, Duel[] duels) throws SQLException {
    var versions = new LinkedHashSet<String>();
    for (Duel duel : duels) {
      versions.add(duel.first());
      versions.add(duel.second());
    }
    int place = 1;
    for (String version : versions) {
      database.execute(
          "INSERT INTO tournament_participants (tournament_id, place, strategy_version_id)"
              + " VALUES ('"
              + tournamentId
              + "', "
              + place++
              + ", '"
              + version
              + "')");
    }
  }

  private String addMatch(Duel duel) throws SQLException {
    var matchId = UUID.randomUUID().toString();
    database.execute(
        "INSERT INTO matches VALUES ('"
            + matchId
            + "', '"
            + duel.result().status
            + "', 1, 1, 0, 1, 4, 500, 10, 1000, 1, 2, 2, 6, 2, 8, 5, 20)");
    addSeat(matchId, 1, duel.first(), duel.result().firstSeat);
    addSeat(matchId, 2, duel.second(), duel.result().secondSeat);
    return matchId;
  }

  private void addSeat(String matchId, int seat, String version, String standing)
      throws SQLException {
    database.execute(
        "INSERT INTO match_seats (match_id, seat, strategy_version_id, credits, bankrupt)"
            + " VALUES ('"
            + matchId
            + "', "
            + seat
            + ", '"
            + version
            + "', "
            + standing
            + ")");
  }

  private void endSeat(String matchId, int seat, String standing) throws SQLException {
    database.execute(
        "UPDATE match_seats SET (credits, bankrupt) = ROW("
            + standing
            + ") WHERE match_id = '"
            + matchId
            + "' AND seat = "
            + seat);
  }
}
