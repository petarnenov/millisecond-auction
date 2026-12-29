package io.github.petarnenov.millisecondauction.api.application.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.api.application.live.EventStream;
import io.github.petarnenov.millisecondauction.api.application.live.LiveMatches;
import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Whether a viewer follows the live feed or the stored log. */
@Timeout(value = 1, unit = TimeUnit.MINUTES)
class WatchMatchTest {

  private static final UUID MATCH = new UUID(4, 4);

  private final FakeMatchStore matches = new FakeMatchStore();
  private final LiveMatches liveMatches = new LiveMatches();
  private final WatchMatch watchMatch = new WatchMatch(liveMatches, new ReadEventLog(matches));

  @Test
  void followsTheLiveFeedOfAMatchThatHasOne() throws InterruptedException {
    stored("stored 1", "stored 2");
    var feed = liveMatches.open(MATCH);
    feed.append("live 1");
    feed.append("live 2");

    var stream = watchMatch.watch(MATCH, 2);
    liveMatches.finish(MATCH);

    assertEquals(List.of("live 2"), read(stream));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4})
  void givesTheStoredLinesFromTheAskedSequenceNumberOn(int from) throws InterruptedException {
    var lines = List.of("one", "two", "three");
    stored("one", "two", "three");

    var stream = watchMatch.watch(MATCH, from);

    assertEquals(lines.subList(from - 1, lines.size()), read(stream));
  }

  @ParameterizedTest
  @ValueSource(longs = {0, -1, Long.MIN_VALUE})
  void refusesASequenceNumberBelowOneAlsoForALiveMatch(long from) {
    liveMatches.open(MATCH);

    assertThrows(InvalidMatchException.class, () -> watchMatch.watch(MATCH, from));
  }

  @Test
  void refusesAnUnknownMatch() {
    assertThrows(UnknownMatchException.class, () -> watchMatch.watch(MATCH, 1));
  }

  @ParameterizedTest
  @ValueSource(strings = {"VOID", "RUNNING"})
  void refusesAMatchWithoutAFeedAndWithoutAStoredLog(String status) {
    matches.report = new MatchReport(MATCH, MatchStatus.valueOf(status), List.of());

    assertThrows(EventsUnavailableException.class, () -> watchMatch.watch(MATCH, 1));
  }

  private void stored(String... lines) {
    matches.report = new MatchReport(MATCH, MatchStatus.FINISHED, List.of());
    matches.storedLines = List.of(lines);
  }

  private static List<String> read(EventStream stream) throws InterruptedException {
    var lines = new ArrayList<String>();
    for (Optional<String> line = stream.next(); line.isPresent(); line = stream.next()) {
      lines.add(line.get());
    }
    return lines;
  }
}
