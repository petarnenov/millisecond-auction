package io.github.petarnenov.millisecondauction.runnerprotocol.message;

public final class RunnerHandshake {

  /**
   * The one line a runner gives once it accepts connections: on its standard output, or over the
   * lease when it grants one.
   */
  public static final String READY_LINE = "READY";

  private RunnerHandshake() {}
}
