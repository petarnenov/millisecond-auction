package io.github.petarnenov.millisecondauction.api.adapter.in.rest.error;

import io.github.petarnenov.millisecondauction.api.application.store.StoreUnavailableException;
import io.github.petarnenov.millisecondauction.api.application.strategy.HouseStrategyException;
import io.github.petarnenov.millisecondauction.api.application.strategy.ValidationUnavailableException;
import io.github.petarnenov.millisecondauction.api.domain.strategy.InvalidStrategyException;
import io.micronaut.context.annotation.Factory;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Answers each failure of the strategy use cases with its status and fixed body. */
@Factory
final class StrategyFailureHandlers {

  private static final Logger LOG = LoggerFactory.getLogger(StrategyFailureHandlers.class);

  @Singleton
  ExceptionHandler<HouseStrategyException, HttpResponse<ErrorResponse>> houseStrategy() {
    return (request, failure) -> ErrorCode.HOUSE_STRATEGY.answer(HttpStatus.CONFLICT);
  }

  @Singleton
  ExceptionHandler<InvalidStrategyException, HttpResponse<ErrorResponse>> invalidStrategy() {
    return (request, failure) -> ErrorCode.INVALID_REQUEST.answer(HttpStatus.BAD_REQUEST);
  }

  @Singleton
  ExceptionHandler<StoreUnavailableException, HttpResponse<ErrorResponse>> storeUnavailable() {
    return (request, failure) -> {
      LOG.error("The store cannot be reached", failure);
      return ErrorCode.STORE_UNAVAILABLE.answer(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }

  @Singleton
  ExceptionHandler<ValidationUnavailableException, HttpResponse<ErrorResponse>>
      validationUnavailable() {
    return (request, failure) -> {
      LOG.error("A validation ended without a result", failure);
      return ErrorCode.VALIDATION_UNAVAILABLE.answer(HttpStatus.SERVICE_UNAVAILABLE);
    };
  }
}
