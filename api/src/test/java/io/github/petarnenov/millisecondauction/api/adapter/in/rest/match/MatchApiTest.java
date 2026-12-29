package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Refusal;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.loop.MatchLoop;
import io.github.petarnenov.millisecondauction.engine.match.Economy;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** One practice match between the house bots, read back through HTTP. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchApiTest {

  private static final long SEED = 20261228;

  private static TestDatabase database;
  private static TestApi api;
  private static MatchClient client;
  private static List<String> versions;
  private static String matchId;
  private static Map<String, Object> report;
  private static byte[] log;
  private static List<String> lines;

  @BeforeAll
  static void playAMatch() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    client = new MatchClient(api);
    // Seated in reverse, so that the order of the engine differs from the order of the seats.
    versions = client.houseVersions().reversed();
    matchId = client.start(versions, SEED, new Fee(1, 50));
    report = client.awaitEnd(matchId);
    log = api.bytes(eventsRequest("")).body();
    lines = client.lines(matchId, "");
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @Test
  void finishesAPracticeMatchAgainstTheHouseBots() {
    assertEquals(matchId, report.get("matchId"));
    assertEquals("FINISHED", report.get("status"));
  }

  @Test
  void keepsEveryInputOfTheMatch() throws SQLException {
    assertEquals(List.of("1 20261228 1 50 4 500 10 1000 1 2 2 6 2 8 5 20"), storedInputs());
    assertEquals(
        versions,
        database.column(
            "SELECT strategy_version_id::text FROM match_seats WHERE match_id = ?::uuid"
                + " ORDER BY seat",
            matchId));
  }

  @Test
  void answersTheBytesTheEngineSerializesForTheSameInputs() throws Exception {
    var replayed = new EventLogSerializer().serialize(replay());

    assertArrayEquals(replayed, log);
  }

  @Test
  void answersTheStandingsOfTheEngineInItsOrder() throws Exception {
    var expected =
        Standings.of(replay()).bots().stream()
            .map(standing ->
                standing.bot().number()
                    + " "
                    + versions.get(standing.bot().number() - 1)
                    + " "
                    + standing.credits()
                    + " "
                    + standing.bankrupt())
            .toList();

    @SuppressWarnings("unchecked")
    var standings = (List<Map<String, Object>>) report.get("standings");
    var actual =
        standings.stream()
            .map(place ->
                place.get("seat")
                    + " "
                    + place.get("strategyVersionId")
                    + " "
                    + place.get("credits")
                    + " "
                    + place.get("bankrupt"))
            .toList();

    assertEquals(expected, actual);
    // Otherwise the order of the seats would pass for the order of the engine.
    assertNotEquals(
        List.of(1, 2, 3, 4), standings.stream().map(place -> place.get("seat")).toList());
  }

  @Test
  void answersTheHashOfEveryStrategyInTheOrderOfTheSeats() {
    var expected = houseCodes().stream().map(MatchClient::codeHashOf).toList();

    assertEquals(expected, report.get("codeHashes"));
  }

  @Test
  void answersNoCodeWithTheReport() {
    var answer = client.match(matchId).body();

    houseCodes().stream()
        .flatMap(String::lines)
        .map(String::strip)
        .filter(line -> line.length() > 8)
        .forEach(line -> assertFalse(answer.contains(line), line));
  }

  @Test
  void keepsTheCodeHashesOutOfTheEvents() {
    var events = String.join(" ", lines);

    assertFalse(events.contains("codeHashes"));
    houseCodes().forEach(code -> assertFalse(events.contains(MatchClient.codeHashOf(code))));
  }

  @Test
  void answersEqualHashesForEqualCodeBeyondAscii() {
    // Characters of two, three and four bytes in UTF-8, in a comment.
    var beyondAscii =
        Character.toString(0xE9) + Character.toString(0x20AC) + Character.toString(0x1F600);
    var code = MatchClient.resourceText("/strategies/house/greedy.js") + "// " + beyondAscii;
    var first = savedCode("accented", code);
    var second = savedCode("accented again", code);

    var equal = client.start(List.of(first, second), SEED, Fee.NONE);

    var hash = MatchClient.codeHashOf(code);
    assertEquals(List.of(hash, hash), client.awaitEnd(equal).get("codeHashes"));
  }

  private static String savedCode(String name, String code) {
    var response = api.save(name, code);
    assertEquals(201, response.statusCode(), response.body());
    return (String) api.object(response).get("versionId");
  }

  /** The code of the house bots as they are seated in the match, seat 1 first. */
  private static List<String> houseCodes() {
    return Stream.of("chaos", "miser", "sniper", "greedy")
        .map(name -> MatchClient.resourceText("/strategies/house/" + name + ".js"))
        .toList();
  }

  @Test
  void numbersTheEventsFromOneWithoutAGap() {
    var sequences =
        lines.stream()
            .map(line -> ((Number) api.object(line).get("sequence")).longValue())
            .toList();

    assertEquals(IntStream.rangeClosed(1, lines.size()).asLongStream().boxed().toList(), sequences);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, 0.5, 1})
  void answersExactlyTheEventsFromASequenceNumberOn(double position) {
    int from = 1 + (int) (position * (lines.size() - 1));

    var answered = client.lines(matchId, "?from=" + from);

    assertEquals(lines.subList(from - 1, lines.size()), answered);
  }

  @ParameterizedTest
  @ValueSource(longs = {1, 1_000_000, Long.MAX_VALUE})
  void answersNothingBeyondTheLastEvent(long beyond) {
    long from = beyond == Long.MAX_VALUE ? beyond : lines.size() + beyond;

    var response = client.events(matchId, "?from=" + from);

    assertEquals(200, response.statusCode());
    assertEquals("", response.body());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"0", "-1", "-9223372036854775808", "9223372036854775808", "abc", "1.5", ""})
  void refusesAFromThatIsNoSequenceNumber(String from) {
    client.assertInvalidRequest(client.events(matchId, "?from=" + from));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"application/json", "application/x-ndjson", "*/*"})
  void answersTheEventsAsJsonLinesWhateverIsAccepted(String accepted) {
    HttpResponse<byte[]> response = api.bytes(eventsRequest(accepted, ""));

    assertEquals(200, response.statusCode());
    assertEquals(
        "application/x-ndjson", response.headers().firstValue("Content-Type").orElseThrow());
    assertArrayEquals(log, response.body());
    assertEquals('\n', response.body()[response.body().length - 1]);
  }

  @ParameterizedTest
  @ValueSource(strings = {"application/json", "application/x-ndjson", "*/*"})
  void answersTheErrorsOfTheEventsWhateverIsAccepted(String accepted) {
    var unknown = "/api/matches/" + UUID.randomUUID() + "/events";

    client.assertError(
        api.send(api.request(unknown).header("Accept", accepted)),
        new Refusal(404, "NOT_FOUND", "There is nothing at this address."));
    client.assertInvalidRequest(
        api.send(
            api.request("/api/matches/" + matchId + "/events?from=0").header("Accept", accepted)));
    client.assertInvalidRequest(
        api.send(api.request("/api/matches/not-an-id/events").header("Accept", accepted)));
  }

  private static HttpRequest.Builder eventsRequest(String query) {
    return api.request("/api/matches/" + matchId + "/events" + query);
  }

  private static HttpRequest.Builder eventsRequest(String accepted, String query) {
    var request = eventsRequest(query);
    return accepted == null ? request : request.header("Accept", accepted);
  }

  private static List<String> storedInputs() throws SQLException {
    return database.column(
        "SELECT concat_ws(' ', engine_version, seed, fee_credits, fee_instructions, cores,"
            + " rounds, virtual_millis_per_slice, starting_credits, reserve_price,"
            + " rounds_between_jobs, size_min, size_max, slack_min, slack_max, reward_min,"
            + " reward_max) FROM matches WHERE id = ?::uuid",
        matchId);
  }

  /** A second run of the engine, built from what the database keeps and nothing of the log. */
  private static EventLog replay() throws SQLException, IOException {
    var codes =
        database.column(
            "SELECT v.code FROM match_seats s"
                + " JOIN strategy_versions v ON v.id = s.strategy_version_id"
                + " WHERE s.match_id = ?::uuid ORDER BY s.seat",
            matchId);
    Map<BotId, StrategySource> strategies = new LinkedHashMap<>();
    codes.forEach(
        code -> strategies.put(new BotId(strategies.size() + 1), new StrategySource(code)));
    long[] stored =
        Arrays.stream(storedInputs().getFirst().split(" ")).mapToLong(Long::parseLong).toArray();
    var configuration =
        new MatchConfiguration(
            new MatchFormat(codes.size(), (int) stored[4], (int) stored[5], (int) stored[6]),
            new Economy(stored[7], stored[8], new ThinkingFeeRate(stored[2], stored[3])),
            new JobStreamSettings(
                (int) stored[9],
                new IntRange((int) stored[10], (int) stored[11]),
                new IntRange((int) stored[12], (int) stored[13]),
                new IntRange((int) stored[14], (int) stored[15])),
            stored[1]);
    try (var workspace = new RunnerWorkspace()) {
      var port = new RunnerDecisionPort(workspace.botRunnerHost(), strategies);
      return new MatchLoop(port).play(new MatchId(UUID.fromString(matchId)), configuration);
    }
  }
}
