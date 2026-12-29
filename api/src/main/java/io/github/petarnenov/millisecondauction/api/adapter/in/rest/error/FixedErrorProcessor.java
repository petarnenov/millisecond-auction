package io.github.petarnenov.millisecondauction.api.adapter.in.rest.error;

import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.MutableHttpResponse;
import io.micronaut.http.server.exceptions.response.ErrorContext;
import io.micronaut.http.server.exceptions.response.ErrorResponseProcessor;
import jakarta.inject.Singleton;

/** Gives the errors of the framework a fixed body; its own texts can repeat the request. */
@Singleton
final class FixedErrorProcessor implements ErrorResponseProcessor<ErrorResponse> {

  @Override
  public MutableHttpResponse<ErrorResponse> processResponse(
      ErrorContext errorContext, MutableHttpResponse<?> baseResponse) {
    return baseResponse
        .contentType(MediaType.APPLICATION_JSON_TYPE)
        .body(codeOf(baseResponse.code()).body());
  }

  private static ErrorCode codeOf(int status) {
    if (status == HttpStatus.BAD_REQUEST.getCode()) {
      return ErrorCode.INVALID_REQUEST;
    }
    if (status == HttpStatus.NOT_FOUND.getCode()) {
      return ErrorCode.NOT_FOUND;
    }
    if (status == HttpStatus.INTERNAL_SERVER_ERROR.getCode()) {
      return ErrorCode.INTERNAL_ERROR;
    }
    return ErrorCode.REQUEST_REFUSED;
  }
}
