package io.github.petarnenov.millisecondauction.api.application.strategy;

/** A player tried to save under the name of a house bot. */
public final class HouseStrategyException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public HouseStrategyException() {
    super("The name belongs to a house bot");
  }
}
