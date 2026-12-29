package io.github.petarnenov.millisecondauction.api.adapter.in.rest.error;

import io.github.petarnenov.millisecondauction.api.application.tournament.UnknownTournamentException;
import io.github.petarnenov.millisecondauction.api.domain.tournament.InvalidTournamentException;
import io.micronaut.context.annotation.Factory;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;

/** Answers each failure of the tournament use cases with its status and fixed body. */
@Factory
final class TournamentFailureHandlers {

  @Singleton
  ExceptionHandler<InvalidTournamentException, HttpResponse<ErrorResponse>> invalidTournament() {
    return (request, failure) -> ErrorCode.INVALID_REQUEST.answer(HttpStatus.BAD_REQUEST);
  }

  @Singleton
  ExceptionHandler<UnknownTournamentException, HttpResponse<ErrorResponse>> unknownTournament() {
    return (request, failure) -> ErrorCode.NOT_FOUND.answer(HttpStatus.NOT_FOUND);
  }
}
