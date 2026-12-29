package io.github.petarnenov.millisecondauction.api.adapter.in.rest.strategy;

import io.github.petarnenov.millisecondauction.api.application.strategy.ListStrategies;
import io.github.petarnenov.millisecondauction.api.application.strategy.SaveStrategy;
import io.github.petarnenov.millisecondauction.api.application.strategy.ValidateStrategy;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Status;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import java.util.List;

@Controller("/api/strategies")
@ExecuteOn(TaskExecutors.BLOCKING)
final class StrategyController {

  private final SaveStrategy saveStrategy;
  private final ListStrategies listStrategies;
  private final ValidateStrategy validateStrategy;

  StrategyController(
      SaveStrategy saveStrategy, ListStrategies listStrategies, ValidateStrategy validateStrategy) {
    this.saveStrategy = saveStrategy;
    this.listStrategies = listStrategies;
    this.validateStrategy = validateStrategy;
  }

  @Post
  @Status(HttpStatus.CREATED)
  SavedStrategyResponse save(@Body SaveStrategyRequest request) {
    StrategyVersion saved =
        saveStrategy.save(new StrategyName(request.name()), new StrategyCode(request.code()));
    return SavedStrategyResponse.of(saved);
  }

  @Get
  List<StrategyResponse> list() {
    return listStrategies.list().stream().map(StrategyResponse::of).toList();
  }

  @Post("/validate")
  ValidationResponse validate(@Body ValidateStrategyRequest request) {
    return ValidationResponse.of(validateStrategy.validate(new StrategyCode(request.code())));
  }
}
