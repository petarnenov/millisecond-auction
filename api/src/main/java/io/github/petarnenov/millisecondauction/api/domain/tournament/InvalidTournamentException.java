package io.github.petarnenov.millisecondauction.api.domain.tournament;

/** A request for a tournament that cannot be accepted. */
public final class InvalidTournamentException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InvalidTournamentException(String reason) {
    super(reason);
  }
}
