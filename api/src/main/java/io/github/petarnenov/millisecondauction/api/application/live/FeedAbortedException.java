package io.github.petarnenov.millisecondauction.api.application.live;

/** The feed ended without a confirmed result, so its lines are not a complete log. */
public final class FeedAbortedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public FeedAbortedException() {
    super("The feed was aborted");
  }
}
