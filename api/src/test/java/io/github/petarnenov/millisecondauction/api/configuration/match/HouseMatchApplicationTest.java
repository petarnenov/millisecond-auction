package io.github.petarnenov.millisecondauction.api.configuration.match;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The house match command as its own Java process with the installed bot runner. */
@Timeout(value = 5, unit = TimeUnit.MINUTES)
class HouseMatchApplicationTest {

  private static final String RATE = "1/50";
  private static final String USAGE_TEXT = "usage: house-match <seed> <credits>/<instructions>\n";
  private static final String VOID_TEXT = "house match: the match is void, there is no result\n";
  private static final String FAILED_TEXT = "house match: the match could not be played\n";

  private static final Pattern EVENT =
      Pattern.compile(
          "\\{\"match\":\"[0-9a-f-]{36}\",\"sequence\":(\\d+),\"round\":(\\d+),"
              + "\"type\":\"([A-Z_]+)\".*}");
  private static final Pattern BID_SEAT =
      Pattern.compile("\"type\":\"BID_SUBMITTED\",\"bot\":(\\d+),");
  private static final Pattern CHAOS_BID =
      Pattern.compile(
          "\"round\":(\\d+),\"type\":\"BID_SUBMITTED\",\"bot\":4,(\"job\":\\d+,\"price\":\\d+)");

  @AutoClose private final HouseMatchProcess command = new HouseMatchProcess();

  @TempDir private Path emptyLibraries;

  @Test
  void printsTheWholeEventLogAndLeavesNoRunnerBehind() throws IOException, InterruptedException {
    var run = command.play("1", RATE);

    assertEquals("", run.errorText());
    assertEquals(0, run.exitCode());
    var lines = run.outputLines();
    var events = lines.stream().map(HouseMatchApplicationTest::event).toList();
    assertEquals(
        IntStream.rangeClosed(1, lines.size()).mapToObj(Integer::toString).toList(),
        events.stream().map(List::getFirst).toList());
    assertTrue(lines.getFirst().contains("\"bots\":5,\"cores\":4,\"rounds\":500,"));
    assertEquals(List.of("500", "MATCH_ENDED"), events.getLast().subList(1, 3));
    assertEquals(500, count(events, "CLEARING_PRICE_SET"));
    assertEquals(0, count(events, "DECISION_FAILED"));
    assertEquals(Set.of("1", "2", "3", "4", "5"), seatsThatBid(lines));
    assertFalse(run.runners().isEmpty(), "no runner process was seen");
    assertTrue(run.runners().stream().noneMatch(ProcessHandle::isAlive), "a runner is alive");
    assertEquals(List.of(), command.runtimeLeftOvers());
  }

  @Test
  void printsIdenticalBytesForTheSameSeed() throws IOException, InterruptedException {
    var first = command.play("20261228", RATE);
    var second = command.play("20261228", RATE);

    assertEquals(0, first.exitCode());
    assertEquals(0, second.exitCode());
    assertTrue(first.output().length > 0, "nothing was printed");
    assertEquals(new String(first.output(), UTF_8), new String(second.output(), UTF_8));
  }

  @Test
  void letsTheSeedChangeTheBidsOfChaos() throws IOException, InterruptedException {
    var one = chaosBids(command.play("1", RATE));
    var other = chaosBids(command.play("2", RATE));

    assertFalse(one.isEmpty());
    assertFalse(other.isEmpty());
    assertNotEquals(one, other);
  }

  static Stream<Arguments> wrongArguments() {
    return Stream.of(
        Arguments.of("seed is no number", List.of("seven", RATE)),
        Arguments.of("rate without a slash", List.of("1", "50")),
        Arguments.of("rate with three parts", List.of("1", "1/50/2")),
        Arguments.of("rate is no number", List.of("1", "one/50")),
        Arguments.of("negative fee", List.of("1", "-1/50")),
        Arguments.of("fee for no instructions", List.of("1", "1/0")),
        Arguments.of("missing rate", List.of("1")),
        Arguments.of("too many", List.of("1", RATE, "2")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("wrongArguments")
  void refusesWrongArgumentsWithTheUsageText(String name, List<String> arguments)
      throws IOException, InterruptedException {
    var run = command.play(arguments.toArray(String[]::new));

    assertEquals(USAGE_TEXT, run.errorText());
    assertEquals(0, run.output().length);
    assertEquals(2, run.exitCode());
  }

  @Test
  void showsOnlyTheVoidTextWhenTheRunnerCannotStart() throws IOException, InterruptedException {
    var run = command.withRunnerLibraries(emptyLibraries).play("1", RATE);

    assertEquals(VOID_TEXT, run.errorText());
    assertEquals(0, run.output().length);
    assertEquals(1, run.exitCode());
    assertTrue(command.log("runner-errors.log").contains("Could not find or load main class"));
    assertTrue(command.log("house-match.log").contains("MatchVoidedException"));
    assertEquals(List.of(), command.runtimeLeftOvers());
  }

  @Test
  void showsOnlyTheGeneralTextWhenTheCommandCannotBeSetUp()
      throws IOException, InterruptedException {
    var run = command.withoutRunnerLibraries().play("1", RATE);

    assertEquals(FAILED_TEXT, run.errorText());
    assertEquals(0, run.output().length);
    assertEquals(1, run.exitCode());
    assertTrue(command.log("house-match.log").contains("botRunner.lib"));
  }

  /** The number, round and type of one line of the log. */
  private static List<String> event(String line) {
    var matcher = EVENT.matcher(line);
    assertTrue(matcher.matches(), line);
    return List.of(matcher.group(1), matcher.group(2), matcher.group(3));
  }

  private static long count(List<List<String>> events, String type) {
    return events.stream().filter(event -> event.getLast().equals(type)).count();
  }

  private static Set<String> seatsThatBid(List<String> lines) {
    return lines.stream()
        .flatMap(line -> BID_SEAT.matcher(line).results())
        .map(found -> found.group(1))
        .collect(Collectors.toSet());
  }

  // Without the match ID and the sequence numbers, which differ with the seed in any case.
  private static List<String> chaosBids(HouseMatchProcess.Run run) {
    assertEquals(0, run.exitCode());
    return run.outputLines().stream()
        .flatMap(line -> CHAOS_BID.matcher(line).results())
        .map(found -> found.group(1) + " " + found.group(2))
        .toList();
  }
}
