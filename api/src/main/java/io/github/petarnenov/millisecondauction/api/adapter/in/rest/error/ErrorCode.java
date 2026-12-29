package io.github.petarnenov.millisecondauction.api.adapter.in.rest.error;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;

enum ErrorCode {
  INVALID_REQUEST("The request is not valid."),
  NOT_FOUND("There is nothing at this address."),
  STRATEGY_NOT_FOUND("A chosen strategy version does not exist."),
  EVENTS_UNAVAILABLE("The match has no stored events."),
  HOUSE_STRATEGY("The name belongs to a house bot."),
  VALIDATION_UNAVAILABLE("The strategy cannot be validated at the moment."),
  STORE_UNAVAILABLE("The data cannot be reached at the moment."),
  REQUEST_REFUSED("The request was refused."),
  INTERNAL_ERROR("The request failed.");

  private final String message;

  ErrorCode(String message) {
    this.message = message;
  }

  ErrorResponse body() {
    return new ErrorResponse(this, message);
  }

  // The type is set, because a route can offer another one for its successful answer.
  HttpResponse<ErrorResponse> answer(HttpStatus status) {
    return HttpResponse.<ErrorResponse>status(status)
        .contentType(MediaType.APPLICATION_JSON_TYPE)
        .body(body());
  }
}
