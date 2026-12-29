package io.github.petarnenov.millisecondauction.api.configuration.runner;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerHost;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerSettings;
import io.github.petarnenov.millisecondauction.api.application.match.DecisionPorts;
import io.github.petarnenov.millisecondauction.api.application.strategy.TrialPorts;
import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Factory;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import java.nio.file.Path;

@Factory
class RunnerFactory {

  // A safety stop kills the whole runner process, so matches and validations do not share one.
  private static final String MATCHES = "matches";
  private static final String VALIDATIONS = "validations";

  // Created with the context, so that a missing setting stops the start.
  @Context
  @Named(MATCHES)
  @Bean(preDestroy = "close")
  RunnerHost matchRunnerHost(RunnerProperties properties) {
    return runnerHost(properties);
  }

  @Context
  @Named(VALIDATIONS)
  @Bean(preDestroy = "close")
  RunnerHost validationRunnerHost(RunnerProperties properties) {
    return runnerHost(properties);
  }

  private static RunnerHost runnerHost(RunnerProperties properties) {
    InstalledRunner runner = new InstalledRunner(Path.of(properties.getLib()));
    return new RunnerHost(
        new RunnerSettings(runner.command(), Path.of(System.getProperty("java.io.tmpdir"))));
  }

  @Singleton
  TrialPorts trialPorts(@Named(VALIDATIONS) RunnerHost host) {
    return strategies -> new RunnerDecisionPort(host, strategies);
  }

  @Singleton
  DecisionPorts decisionPorts(@Named(MATCHES) RunnerHost host) {
    return strategies -> new RunnerDecisionPort(host, strategies);
  }
}
