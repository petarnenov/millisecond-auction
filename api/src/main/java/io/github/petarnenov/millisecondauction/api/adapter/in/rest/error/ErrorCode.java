package io.github.petarnenov.millisecondauction.api.adapter.in.rest.error;

enum ErrorCode {
  INVALID_REQUEST("The request is not valid."),
  NOT_FOUND("There is nothing at this address."),
  HOUSE_STRATEGY("The name belongs to a house bot."),
  VALIDATION_UNAVAILABLE("The strategy cannot be validated at the moment."),
  STORE_UNAVAILABLE("The strategies cannot be reached at the moment."),
  REQUEST_REFUSED("The request was refused."),
  INTERNAL_ERROR("The request failed.");

  private final String message;

  ErrorCode(String message) {
    this.message = message;
  }

  ErrorResponse body() {
    return new ErrorResponse(this, message);
  }
}
