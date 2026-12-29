package io.github.petarnenov.millisecondauction.api.configuration.runner;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.LeasedRunnerSettings;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerDecisionPort;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerHost;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerSettings;
import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerStarter;
import io.github.petarnenov.millisecondauction.api.application.match.DecisionPorts;
import io.github.petarnenov.millisecondauction.api.application.strategy.TrialPorts;
import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.exceptions.ConfigurationException;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import java.nio.file.Path;
import java.util.Optional;

@Factory
class RunnerFactory {

  // A safety stop kills the whole runner process, so matches and validations do not share one.
  private static final String MATCHES = "matches";
  private static final String VALIDATIONS = "validations";
  private static final String ONE_RUNNER_SETTING =
      "exactly one of BOT_RUNNER_LIB and BOT_RUNNER_SOCKETS must be set";

  // Created with the context, so that a missing setting stops the start.
  @Context
  @Named(MATCHES)
  @Bean(preDestroy = "close")
  RunnerHost matchRunnerHost(RunnerProperties properties) {
    return runnerHost(properties, MATCHES);
  }

  @Context
  @Named(VALIDATIONS)
  @Bean(preDestroy = "close")
  RunnerHost validationRunnerHost(RunnerProperties properties) {
    return runnerHost(properties, VALIDATIONS);
  }

  private static RunnerHost runnerHost(RunnerProperties properties, String purpose) {
    Optional<Path> libraries = properties.libraries();
    Optional<Path> sockets = properties.socketsDirectory();
    if (libraries.isPresent() == sockets.isPresent()) {
      throw new ConfigurationException(ONE_RUNNER_SETTING);
    }
    RunnerStarter starter =
        sockets
            .<RunnerStarter>map(directory -> new LeasedRunnerSettings(directory.resolve(purpose)))
            .orElseGet(() -> childProcess(libraries.orElseThrow()));
    return new RunnerHost(starter);
  }

  private static RunnerStarter childProcess(Path libraries) {
    return new RunnerSettings(
        new InstalledRunner(libraries).command(), Path.of(System.getProperty("java.io.tmpdir")));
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
