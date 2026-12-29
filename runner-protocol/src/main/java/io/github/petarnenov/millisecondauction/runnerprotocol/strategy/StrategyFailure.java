package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

public enum StrategyFailure {
  INVALID_OUTPUT,
  EXCEPTION,
  LIMIT_EXCEEDED,
  SYNTAX_ERROR,
  MISSING_DECIDE
}
