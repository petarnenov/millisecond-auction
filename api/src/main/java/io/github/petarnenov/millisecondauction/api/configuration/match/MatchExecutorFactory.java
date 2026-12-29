package io.github.petarnenov.millisecondauction.api.configuration.match;

import io.github.petarnenov.millisecondauction.api.application.match.StartMatch;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.event.ShutdownEvent;
import io.micronaut.runtime.event.annotation.EventListener;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import java.time.Duration;
import java.util.concurrent.Executor;

@Factory
@Singleton
class MatchExecutorFactory {

  private static final Duration END_TIMEOUT = Duration.ofSeconds(15);

  private final MatchExecutor executor = new MatchExecutor(END_TIMEOUT);

  @Singleton
  @Named(StartMatch.EXECUTOR)
  Executor matchExecutor() {
    return executor;
  }

  // The context publishes this before it destroys any bean, so the running match still has its
  // runner and the data source while it ends.
  @EventListener
  void stopPlaying(ShutdownEvent event) {
    executor.close();
  }
}
