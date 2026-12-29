package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;

/** What was wrong with a strategy, and the round in which it showed. */
public record ValidationProblem(Code code, int round) {

  public enum Code {
    SYNTAX_ERROR,
    MISSING_DECIDE,
    INVALID_OUTPUT,
    EXCEPTION,
    LIMIT_EXCEEDED;

    static Code of(StrategyFailure failure) {
      return switch (failure) {
        case SYNTAX_ERROR -> SYNTAX_ERROR;
        case MISSING_DECIDE -> MISSING_DECIDE;
        case INVALID_OUTPUT -> INVALID_OUTPUT;
        case EXCEPTION -> EXCEPTION;
        case LIMIT_EXCEEDED -> LIMIT_EXCEEDED;
      };
    }

    static Code of(DecisionFailure failure) {
      return switch (failure) {
        case INVALID_OUTPUT -> INVALID_OUTPUT;
        case EXCEPTION -> EXCEPTION;
        case LIMIT_EXCEEDED -> LIMIT_EXCEEDED;
      };
    }
  }
}
