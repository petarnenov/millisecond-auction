package io.github.petarnenov.millisecondauction.api.adapter.in.rest.strategy;

import io.github.petarnenov.millisecondauction.api.application.strategy.ValidationProblem;
import io.github.petarnenov.millisecondauction.api.application.strategy.ValidationResult;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.serde.annotation.SerdeableGenerated;

/** The problem is left out of a valid result. */
@Serdeable
// The generated serializers do not compile under -Werror.
@SerdeableGenerated(skip = true)
record ValidationResponse(boolean valid, int rounds, Problem problem) {

  @Serdeable
  // The generated serializers do not compile under -Werror.
  @SerdeableGenerated(skip = true)
  record Problem(ValidationProblem.Code code, int round) {}

  static ValidationResponse of(ValidationResult result) {
    Problem problem =
        result.problem().map(found -> new Problem(found.code(), found.round())).orElse(null);
    return new ValidationResponse(result.valid(), result.rounds(), problem);
  }
}
