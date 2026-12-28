package io.github.petarnenov.millisecondauction.engine.event;

/** The version of the auction rules and of the event content. */
public record EngineVersion(int number) {
  public static final EngineVersion CURRENT = new EngineVersion(1);

  public EngineVersion {
    if (number < 1) {
      throw new IllegalArgumentException("An engine version starts at 1");
    }
  }
}
