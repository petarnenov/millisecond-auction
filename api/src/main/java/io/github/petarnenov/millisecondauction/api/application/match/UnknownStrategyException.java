package io.github.petarnenov.millisecondauction.api.application.match;

/** A chosen strategy version does not exist. */
public final class UnknownStrategyException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public UnknownStrategyException() {
    super("No such strategy version");
  }
}
