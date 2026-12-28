package io.github.petarnenov.millisecondauction.engine.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class EventLogTest {
  private static final MatchId MATCH = new MatchId(new UUID(0, 1));
  private static final MatchId OTHER_MATCH = new MatchId(new UUID(0, 2));

  @Test
  void holdsEventsNumberedFromOneWithoutAGap() {
    var events = numbered(1, 2, 3);

    assertEquals(events, new EventLog(MATCH, events).events());
  }

  static Stream<Named<List<MatchEvent>>> brokenSequences() {
    return Stream.of(
        Named.of("gap", numbered(1, 3)),
        Named.of("duplicate", numbered(1, 2, 2)),
        Named.of("start above one", numbered(2, 3)),
        Named.of("wrong order", numbered(2, 1)),
        Named.of("foreign match", List.of(event(MATCH, 1), event(OTHER_MATCH, 2))));
  }

  @ParameterizedTest
  @MethodSource("brokenSequences")
  void rejectsEventsThatAreNotOneGaplessMatch(List<MatchEvent> events) {
    assertThrows(IllegalArgumentException.class, () -> new EventLog(MATCH, events));
  }

  @Test
  void keepsItsOwnCopyOfTheEvents() {
    var events = new ArrayList<>(numbered(1));
    var log = new EventLog(MATCH, events);

    events.clear();

    assertEquals(numbered(1), log.events());
  }

  private static List<MatchEvent> numbered(long... sequences) {
    return LongStream.of(sequences).mapToObj(sequence -> event(MATCH, sequence)).toList();
  }

  private static MatchEvent event(MatchId match, long sequence) {
    return new MatchEvent(match, sequence, 1, new EventPayload.ClearingPriceSet(1));
  }
}
