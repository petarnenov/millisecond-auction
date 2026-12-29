package io.github.petarnenov.millisecondauction.api.configuration.runner;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerHost;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerSettings;
import io.github.petarnenov.millisecondauction.api.application.strategy.TrialPorts;
import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Factory;
import jakarta.inject.Singleton;
import java.nio.file.Path;

@Factory
class RunnerFactory {

  // Created with the context, so that a missing setting stops the start.
  @Context
  @Bean(preDestroy = "close")
  RunnerHost runnerHost(RunnerProperties properties) {
    InstalledRunner runner = new InstalledRunner(Path.of(properties.getLib()));
    return new RunnerHost(
        new RunnerSettings(runner.command(), Path.of(System.getProperty("java.io.tmpdir"))));
  }

  @Singleton
  TrialPorts trialPorts(RunnerHost host) {
    return strategies -> new RunnerDecisionPort(host, strategies);
  }
}
