package io.github.petarnenov.millisecondauction.api.application.match;

/** There is no match with that ID. */
public final class UnknownMatchException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public UnknownMatchException() {
    super("No such match");
  }
}
