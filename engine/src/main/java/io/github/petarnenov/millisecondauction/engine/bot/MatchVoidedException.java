package io.github.petarnenov.millisecondauction.engine.bot;

/** The match ends without a result, because a decision of a round cannot be known. */
public final class MatchVoidedException extends RuntimeException {
  private static final long serialVersionUID = 1L;
  private static final String MESSAGE = "The match is void: a decision of a round is unknown";

  public MatchVoidedException() {
    super(MESSAGE);
  }

  public MatchVoidedException(Throwable cause) {
    super(MESSAGE, cause);
  }
}
