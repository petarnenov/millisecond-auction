package io.github.petarnenov.millisecondauction.api.adapter.in.rest.error;

import io.github.petarnenov.millisecondauction.api.application.match.EventsUnavailableException;
import io.github.petarnenov.millisecondauction.api.application.match.UnknownMatchException;
import io.github.petarnenov.millisecondauction.api.application.match.UnknownStrategyException;
import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.micronaut.context.annotation.Factory;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;

/** Answers each failure of the match use cases with its status and fixed body. */
@Factory
final class MatchFailureHandlers {

  @Singleton
  ExceptionHandler<InvalidMatchException, HttpResponse<ErrorResponse>> invalidMatch() {
    return (request, failure) -> ErrorCode.INVALID_REQUEST.answer(HttpStatus.BAD_REQUEST);
  }

  @Singleton
  ExceptionHandler<UnknownMatchException, HttpResponse<ErrorResponse>> unknownMatch() {
    return (request, failure) -> ErrorCode.NOT_FOUND.answer(HttpStatus.NOT_FOUND);
  }

  @Singleton
  ExceptionHandler<UnknownStrategyException, HttpResponse<ErrorResponse>> unknownStrategy() {
    return (request, failure) -> ErrorCode.STRATEGY_NOT_FOUND.answer(HttpStatus.NOT_FOUND);
  }

  @Singleton
  ExceptionHandler<EventsUnavailableException, HttpResponse<ErrorResponse>> eventsUnavailable() {
    return (request, failure) -> ErrorCode.EVENTS_UNAVAILABLE.answer(HttpStatus.CONFLICT);
  }
}
