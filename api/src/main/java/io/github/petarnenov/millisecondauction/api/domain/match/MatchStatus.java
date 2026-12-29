package io.github.petarnenov.millisecondauction.api.domain.match;

public enum MatchStatus {
  /** Accepted and not over, waiting for its turn included. */
  RUNNING,
  FINISHED,
  /** Over without a result. */
  VOID
}
