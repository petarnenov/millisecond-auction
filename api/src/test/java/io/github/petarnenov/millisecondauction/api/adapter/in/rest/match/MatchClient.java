package io.github.petarnenov.millisecondauction.api.adapter.in.rest.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The match requests of a client of the running API. */
public final class MatchClient {

  static final List<String> HOUSE_BOTS = List.of("Greedy", "Sniper", "Miser", "Chaos");

  /** The price of thinking: so many credits for every so many instructions. */
  public record Fee(long credits, long instructions) {
    public static final Fee NONE = new Fee(0, 1);
  }

  /** The status and the fixed body of a refused request. */
  record Refusal(int status, String code, String message) {}

  private static final Duration END_DEADLINE = Duration.ofSeconds(60);

  private final TestApi api;

  public MatchClient(TestApi api) {
    this.api = api;
  }

  public String versionOf(String name) {
    return api.objects(api.get("/api/strategies")).stream()
        .filter(strategy -> strategy.get("name").equals(name))
        .map(strategy -> (String) strategy.get("versionId"))
        .findFirst()
        .orElseThrow();
  }

  public List<String> houseVersions() {
    return HOUSE_BOTS.stream().map(this::versionOf).toList();
  }

  String saved(String name, String resource) {
    var response = api.save(name, resourceText(resource));
    assertEquals(201, response.statusCode(), response.body());
    return (String) api.object(response).get("versionId");
  }

  static String resourceText(String resource) {
    try (var source = MatchClient.class.getResourceAsStream(resource)) {
      return new String(source.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /** The SHA-256 of the UTF-8 bytes of a strategy, as 64 lower-case hex characters. */
  public static String codeHashOf(String code) {
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(code.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException("no SHA-256", missing);
    }
  }

  /** A request body; each argument is JSON text, and a null argument leaves its field out. */
  static String body(String versions, String seed, String fee) {
    return Map.of(
            "strategyVersionIds", optional(versions),
            "seed", optional(seed),
            "thinkingFee", optional(fee))
        .entrySet()
        .stream()
        .filter(field -> !field.getValue().isEmpty())
        .map(field -> "\"" + field.getKey() + "\":" + field.getValue())
        .collect(Collectors.joining(",", "{", "}"));
  }

  static String fee(String credits, String instructions) {
    var fields = new ArrayList<String>();
    if (credits != null) {
      fields.add("\"credits\":" + credits);
    }
    if (instructions != null) {
      fields.add("\"instructions\":" + instructions);
    }
    return "{" + String.join(",", fields) + "}";
  }

  static String array(List<String> ids) {
    return ids.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(",", "[", "]"));
  }

  private static String optional(String json) {
    return json == null ? "" : json;
  }

  public String start(List<String> versions, long seed, Fee fee) {
    var feeJson = fee(Long.toString(fee.credits()), Long.toString(fee.instructions()));
    var response = api.post("/api/matches", body(array(versions), Long.toString(seed), feeJson));
    assertEquals(201, response.statusCode(), response.body());
    return (String) api.object(response).get("matchId");
  }

  HttpResponse<String> match(String matchId) {
    return api.get("/api/matches/" + matchId);
  }

  public String status(String matchId) {
    return (String) api.object(match(matchId)).get("status");
  }

  /** Waits until the match is over, and returns its report. */
  public Map<String, Object> awaitEnd(String matchId) {
    var deadline = Instant.now().plus(END_DEADLINE);
    while (status(matchId).equals("RUNNING")) {
      assertTrue(Instant.now().isBefore(deadline), "the match did not end in time");
      pause();
    }
    return api.object(match(matchId));
  }

  private static void pause() {
    try {
      Thread.sleep(20);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("interrupted", interrupted);
    }
  }

  HttpResponse<String> events(String matchId, String query) {
    return api.get("/api/matches/" + matchId + "/events" + query);
  }

  /** The lines of a successful answer, without their line ends. */
  public List<String> lines(String matchId, String query) {
    var response = events(matchId, query);
    assertEquals(200, response.statusCode(), response.body());
    return response.body().lines().toList();
  }

  List<Map<String, Object>> eventsOf(String matchId) {
    return lines(matchId, "").stream().map(api::object).toList();
  }

  void assertError(HttpResponse<String> response, Refusal refusal) {
    var body = Map.of("code", refusal.code(), "message", refusal.message());
    assertEquals(
        List.of(refusal.status(), body),
        List.of(response.statusCode(), api.object(response)),
        response.body());
  }

  void assertInvalidRequest(HttpResponse<String> response) {
    assertError(response, new Refusal(400, "INVALID_REQUEST", "The request is not valid."));
  }

  void assertEventsUnavailable(HttpResponse<String> response) {
    assertError(
        response, new Refusal(409, "EVENTS_UNAVAILABLE", "The match has no stored events."));
  }
}
