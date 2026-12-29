package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient;
import io.github.petarnenov.millisecondauction.api.adapter.in.rest.match.MatchClient.Fee;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The running API with a round gate, and the matches and viewers of a test. */
final class StreamApi implements AutoCloseable {

  static final long SEED = 11;

  final TestDatabase database;
  final TestApi api;
  final MatchClient matches;

  private StreamApi(TestDatabase database, TestApi api) {
    this.database = database;
    this.api = api;
    this.matches = new MatchClient(api);
  }

  static StreamApi start() {
    return start(Map.of());
  }

  static StreamApi start(Map<String, Object> extraSettings) {
    var database = TestDatabase.create();
    return start(database, database.settings(), extraSettings);
  }

  static StreamApi start(
      TestDatabase database, Map<String, Object> settings, Map<String, Object> extraSettings) {
    Map<String, Object> all = new LinkedHashMap<>(settings);
    all.put(RoundGate.PROPERTY, true);
    all.putAll(extraSettings);
    return new StreamApi(database, TestApi.start(all));
  }

  RoundGate gate() {
    return api.bean(RoundGate.class);
  }

  /** A match of the default size between the house bots. */
  String startMatch() {
    return matches.start(matches.houseVersions(), SEED, Fee.NONE);
  }

  String playedMatch() {
    var matchId = startMatch();
    matches.awaitEnd(matchId);
    return matchId;
  }

  /** A match that is held before the decisions of this round. */
  String matchHeldAt(int round) {
    gate().closeAt(round);
    var matchId = startMatch();
    gate().awaitHeld(round);
    return matchId;
  }

  List<String> restLines(String matchId) {
    return matches.lines(matchId, "");
  }

  URI streamAddress(String matchId, String query) {
    var http = api.request("/ws/matches/" + matchId + query).build().uri();
    return URI.create("ws" + http.toString().substring("http".length()));
  }

  StreamClient watch(String matchId, String query) {
    return StreamClient.connect(streamAddress(matchId, query));
  }

  RawViewer watchRaw(String matchId, String query) {
    return RawViewer.connect(streamAddress(matchId, query));
  }

  @Override
  public void close() {
    api.close();
  }
}
