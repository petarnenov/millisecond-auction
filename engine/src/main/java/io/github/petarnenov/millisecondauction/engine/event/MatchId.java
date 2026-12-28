package io.github.petarnenov.millisecondauction.engine.event;

import java.util.UUID;

public record MatchId(UUID value) {
  public MatchId {
    if (value == null) {
      throw new IllegalArgumentException("A match ID needs a value");
    }
  }
}
