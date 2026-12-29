package io.github.petarnenov.millisecondauction.api.application.strategy;

/** A validation ended without a result, so nothing is known about the strategy. */
public final class ValidationUnavailableException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ValidationUnavailableException(Throwable cause) {
    super("The strategy could not be validated", cause);
  }
}
