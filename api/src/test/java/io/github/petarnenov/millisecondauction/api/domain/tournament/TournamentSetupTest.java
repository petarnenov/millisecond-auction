package io.github.petarnenov.millisecondauction.api.domain.tournament;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What a tournament accepts, and the matches that follow from it. */
class TournamentSetupTest {

  private static final long MAX_SAFE_INTEGER = 9_007_199_254_740_991L;
  private static final ThinkingFeeRate FEE = new ThinkingFeeRate(1, 50);

  @ParameterizedTest
  @ValueSource(ints = {2, 8})
  void acceptsTwoToEightVersions(int participants) {
    assertDoesNotThrow(() -> new TournamentSetup(versions(participants), 1, FEE));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 9})
  void refusesFewerThanTwoOrMoreThanEightVersions(int participants) {
    assertRefused(versions(participants));
  }

  static List<List<UUID>> missingOrRepeatedVersions() {
    return Arrays.asList(
        null,
        Arrays.asList(version(1), null),
        List.of(version(1), version(1)),
        List.of(version(1), version(2), version(1)));
  }

  @ParameterizedTest
  @MethodSource("missingOrRepeatedVersions")
  void refusesAMissingOrRepeatedVersion(List<UUID> versions) {
    assertRefused(versions);
  }

  @ParameterizedTest
  @ValueSource(longs = {-MAX_SAFE_INTEGER, 0, MAX_SAFE_INTEGER})
  void acceptsASeedThatJavaScriptKeeps(long seed) {
    assertDoesNotThrow(() -> new TournamentSetup(versions(2), seed, FEE));
  }

  @ParameterizedTest
  @ValueSource(longs = {-MAX_SAFE_INTEGER - 1, MAX_SAFE_INTEGER + 1})
  void refusesASeedThatJavaScriptChanges(long seed) {
    assertThrows(InvalidMatchException.class, () -> new TournamentSetup(versions(2), seed, FEE));
  }

  @Test
  void seatsTheEarlierParticipantFirstInTheOrderOfTheSchedule() {
    var matches = new TournamentSetup(versions(3), 42, FEE).matchSetups();

    assertEquals(
        List.of(
            List.of(version(2), version(3)),
            List.of(version(1), version(2)),
            List.of(version(1), version(3))),
        matches.stream().map(MatchSetup::strategyVersionIds).toList());
  }

  @ParameterizedTest
  @CsvSource({
    "42, 6553311140495313, 6153930008529080, 2780697596929399",
    "-9007199254740991, 6583165588289299, 3693679624391103, 1870929084885207"
  })
  void drawsTheSeedsOfTheMatchesFromTheSeedOfTheTournament(
      long seed, long first, long second, long third) {
    var matches = new TournamentSetup(versions(3), seed, FEE).matchSetups();

    assertEquals(List.of(first, second, third), matches.stream().map(MatchSetup::seed).toList());
  }

  @Test
  void keepsEverySeedOfAFullScheduleWithinWhatJavaScriptKeeps() {
    var seeds = new Random(7);
    var expected = IntStream.range(0, 28).mapToObj(match -> seeds.nextLong() >>> 11).toList();

    var actual =
        new TournamentSetup(versions(8), 7, FEE)
            .matchSetups().stream().map(MatchSetup::seed).toList();

    assertEquals(expected, actual);
    actual.forEach(seed -> assertTrue(seed >= 0 && seed <= MAX_SAFE_INTEGER, seed.toString()));
  }

  @Test
  void givesTheSameMatchesForTheSameSetup() {
    var setup = new TournamentSetup(versions(5), 99, FEE);

    assertEquals(setup.matchSetups(), new TournamentSetup(versions(5), 99, FEE).matchSetups());
  }

  @Test
  void givesEveryMatchTheThinkingFeeOfTheTournament() {
    new TournamentSetup(versions(4), 1, FEE)
        .matchSetups()
        .forEach(match -> assertEquals(FEE, match.thinkingFee()));
  }

  @Test
  void keepsItsVersionsWhenTheGivenListChanges() {
    var given = new ArrayList<>(versions(2));
    var setup = new TournamentSetup(given, 1, FEE);

    given.add(version(3));

    assertEquals(versions(2), setup.strategyVersionIds());
  }

  private static void assertRefused(List<UUID> versions) {
    assertThrows(InvalidTournamentException.class, () -> new TournamentSetup(versions, 1, FEE));
  }

  private static List<UUID> versions(int count) {
    return IntStream.rangeClosed(1, count).mapToObj(TournamentSetupTest::version).toList();
  }

  private static UUID version(int number) {
    return new UUID(0, number);
  }
}
