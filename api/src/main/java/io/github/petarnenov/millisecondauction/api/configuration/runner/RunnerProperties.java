package io.github.petarnenov.millisecondauction.api.configuration.runner;

import io.micronaut.context.annotation.ConfigurationProperties;

@ConfigurationProperties("bot-runner")
class RunnerProperties {

  private String lib;

  /** The directory with the libraries of the installed bot runner. */
  String getLib() {
    return lib;
  }

  void setLib(String lib) {
    this.lib = lib;
  }
}
