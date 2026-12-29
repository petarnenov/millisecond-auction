package io.github.petarnenov.millisecondauction.api.domain.strategy;

/** A strategy name or code that cannot be accepted. */
public final class InvalidStrategyException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InvalidStrategyException(String reason) {
    super(reason);
  }
}
