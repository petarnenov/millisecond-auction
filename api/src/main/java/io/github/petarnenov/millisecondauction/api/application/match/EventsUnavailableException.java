package io.github.petarnenov.millisecondauction.api.application.match;

/** The match has no stored event log: it is running or void. */
public final class EventsUnavailableException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public EventsUnavailableException() {
    super("The match has no stored event log");
  }
}
