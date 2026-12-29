package io.github.petarnenov.millisecondauction.api.application.strategy;

import java.util.Optional;

/** The rounds the strategy answered and, when it failed, the problem that ended the trial. */
public record ValidationResult(int rounds, Optional<ValidationProblem> problem) {

  static ValidationResult passed(int rounds) {
    return new ValidationResult(rounds, Optional.empty());
  }

  static ValidationResult failed(ValidationProblem problem) {
    return new ValidationResult(problem.round() - 1, Optional.of(problem));
  }

  public boolean valid() {
    return problem.isEmpty();
  }
}
