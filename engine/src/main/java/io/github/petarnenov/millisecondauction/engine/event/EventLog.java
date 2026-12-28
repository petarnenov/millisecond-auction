package io.github.petarnenov.millisecondauction.engine.event;

import java.util.List;

/** The events of one match from the first one on, without a gap. */
public record EventLog(MatchId match, List<MatchEvent> events) {
  public EventLog {
    events = List.copyOf(events);
    requireGaplessEventsOf(match, events);
  }

  private static void requireGaplessEventsOf(MatchId match, List<MatchEvent> events) {
    long expected = 1;
    for (MatchEvent event : events) {
      if (!event.match().equals(match)) {
        throw new IllegalArgumentException("A log holds the events of one match only");
      }
      if (event.sequence() != expected) {
        throw new IllegalArgumentException("Sequence numbers start at 1 and have no gap");
      }
      expected++;
    }
  }
}
