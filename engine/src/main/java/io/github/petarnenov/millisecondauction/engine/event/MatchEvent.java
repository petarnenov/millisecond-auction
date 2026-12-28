package io.github.petarnenov.millisecondauction.engine.event;

/** Round 0 is the time before the first round. */
public record MatchEvent(MatchId match, long sequence, int round, EventPayload payload) {
  public MatchEvent {
    if (sequence < 1) {
      throw new IllegalArgumentException("A sequence number starts at 1");
    }
    if (round < 0) {
      throw new IllegalArgumentException("A round number cannot be negative");
    }
  }
}
