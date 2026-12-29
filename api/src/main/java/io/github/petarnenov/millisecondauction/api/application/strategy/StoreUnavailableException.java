package io.github.petarnenov.millisecondauction.api.application.strategy;

public final class StoreUnavailableException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public StoreUnavailableException(Throwable cause) {
    super("The store cannot be reached", cause);
  }
}
