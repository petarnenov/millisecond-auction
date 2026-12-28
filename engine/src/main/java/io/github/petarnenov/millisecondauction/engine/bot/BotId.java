package io.github.petarnenov.millisecondauction.engine.bot;

public record BotId(int number) {
  public BotId {
    if (number < 1) {
      throw new IllegalArgumentException("A seat number starts at 1");
    }
  }
}
