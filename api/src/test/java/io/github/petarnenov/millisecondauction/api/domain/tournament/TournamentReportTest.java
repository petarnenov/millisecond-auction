package io.github.petarnenov.millisecondauction.api.domain.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The status of a tournament follows from its matches. */
class TournamentReportTest {

  @ParameterizedTest
  @CsvSource({
    "FINISHED FINISHED, FINISHED",
    "VOID VOID, FINISHED",
    "FINISHED VOID, FINISHED",
    "RUNNING FINISHED, RUNNING",
    "FINISHED RUNNING, RUNNING",
    "VOID RUNNING, RUNNING"
  })
  void runsWhileOneOfItsMatchesRuns(String matches, TournamentStatus expected) {
    var setup =
        new TournamentSetup(List.of(new UUID(0, 1), new UUID(0, 2)), 1, new ThinkingFeeRate(0, 1));
    var played =
        Arrays.stream(matches.split(" "))
            .map(status -> match(MatchStatus.valueOf(status)))
            .toList();

    assertEquals(expected, new TournamentReport(new UUID(1, 1), setup, played).status());
  }

  private static TournamentMatch match(MatchStatus status) {
    return new TournamentMatch(UUID.randomUUID(), status, 1, List.of(), List.of());
  }
}
