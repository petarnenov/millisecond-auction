package io.github.petarnenov.millisecondauction.api.adapter.in.rest.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The tournament and leaderboard requests of a client of the running API. */
public final class TournamentClient {

  /** The status and the fixed body of a refused request. */
  public record Refusal(int status, String code, String message) {
    public static final Refusal INVALID_REQUEST =
        new Refusal(400, "INVALID_REQUEST", "The request is not valid.");
    public static final Refusal STRATEGY_NOT_FOUND =
        new Refusal(404, "STRATEGY_NOT_FOUND", "A chosen strategy version does not exist.");
    public static final Refusal NOT_FOUND =
        new Refusal(404, "NOT_FOUND", "There is nothing at this address.");
    public static final Refusal STORE_UNAVAILABLE =
        new Refusal(503, "STORE_UNAVAILABLE", "The data cannot be reached at the moment.");
    public static final Refusal INTERNAL_ERROR =
        new Refusal(500, "INTERNAL_ERROR", "The request failed.");
  }

  private static final Duration END_DEADLINE = Duration.ofSeconds(150);

  private final TestApi api;

  public TournamentClient(TestApi api) {
    this.api = api;
  }

  /** A request body; each argument is JSON text, and a null argument leaves its field out. */
  static String body(String versions, String seed, String fee) {
    var fields = new ArrayList<String>();
    addField(fields, "strategyVersionIds", versions);
    addField(fields, "seed", seed);
    addField(fields, "thinkingFee", fee);
    return "{" + String.join(",", fields) + "}";
  }

  private static void addField(List<String> fields, String name, String json) {
    if (json != null) {
      fields.add("\"" + name + "\":" + json);
    }
  }

  static String array(List<String> ids) {
    return ids.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(",", "[", "]"));
  }

  public HttpResponse<String> post(String body) {
    return api.post("/api/tournaments", body);
  }

  public HttpResponse<String> requestStart(List<String> versions, long seed, Fee fee) {
    var feeJson = api.json(Map.of("credits", fee.credits(), "instructions", fee.instructions()));
    return post(body(array(versions), Long.toString(seed), feeJson));
  }

  public String start(List<String> versions, long seed, Fee fee) {
    var response = requestStart(versions, seed, fee);
    assertEquals(201, response.statusCode(), response.body());
    return (String) api.object(response).get("tournamentId");
  }

  public HttpResponse<String> tournament(String tournamentId) {
    return api.get("/api/tournaments/" + tournamentId);
  }

  public Map<String, Object> report(String tournamentId) {
    var response = tournament(tournamentId);
    assertEquals(200, response.statusCode(), response.body());
    return api.object(response);
  }

  @SuppressWarnings("unchecked")
  public static List<Map<String, Object>> matchesOf(Map<String, Object> report) {
    return (List<Map<String, Object>>) report.get("matches");
  }

  public static List<Object> each(List<Map<String, Object>> entries, String field) {
    return entries.stream().map(entry -> entry.get(field)).toList();
  }

  /** Waits until no match of the tournament is running, and returns its report. */
  public Map<String, Object> awaitEnd(String tournamentId) {
    var deadline = Instant.now().plus(END_DEADLINE);
    var report = report(tournamentId);
    while (report.get("status").equals("RUNNING")) {
      assertTrue(Instant.now().isBefore(deadline), "the tournament did not end in time");
      pause();
      report = report(tournamentId);
    }
    return report;
  }

  static void pause() {
    try {
      Thread.sleep(20);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("interrupted", interrupted);
    }
  }

  public HttpResponse<String> requestLeaderboard() {
    return api.get("/api/leaderboard");
  }

  public List<Map<String, Object>> leaderboard() {
    var response = requestLeaderboard();
    assertEquals(200, response.statusCode(), response.body());
    return api.objects(response);
  }

  /** Saves a sample strategy of the test resources and returns its version. */
  public String saved(String name, String resource) {
    var response = api.save(name, resourceText(resource));
    assertEquals(201, response.statusCode(), response.body());
    return (String) api.object(response).get("versionId");
  }

  private static String resourceText(String resource) {
    try (var source = TournamentClient.class.getResourceAsStream(resource)) {
      return new String(source.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /** The answer is exactly the fixed body, and holds none of the raw texts behind the failure. */
  public void assertRefused(HttpResponse<String> response, Refusal refusal, String... rawTexts) {
    var body = Map.of("code", refusal.code(), "message", refusal.message());
    assertEquals(
        List.of(refusal.status(), body),
        List.of(response.statusCode(), api.object(response)),
        response.body());
    for (String rawText : rawTexts) {
      assertFalse(response.body().contains(rawText), rawText);
    }
  }
}
