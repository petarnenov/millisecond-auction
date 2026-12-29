package io.github.petarnenov.millisecondauction.api.application.tournament;

/** There is no tournament with that ID. */
public final class UnknownTournamentException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public UnknownTournamentException() {
    super("No such tournament");
  }
}
