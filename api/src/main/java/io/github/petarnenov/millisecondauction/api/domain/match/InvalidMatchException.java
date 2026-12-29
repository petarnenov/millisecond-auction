package io.github.petarnenov.millisecondauction.api.domain.match;

/** A request for a match, or for its events, that cannot be accepted. */
public final class InvalidMatchException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InvalidMatchException(String reason) {
    super(reason);
  }
}
