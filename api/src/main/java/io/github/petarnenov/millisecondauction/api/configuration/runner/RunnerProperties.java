package io.github.petarnenov.millisecondauction.api.configuration.runner;

import io.micronaut.context.annotation.ConfigurationProperties;
import java.nio.file.Path;
import java.util.Optional;

@ConfigurationProperties("bot-runner")
class RunnerProperties {

  private String lib;
  private String sockets;

  /** The directory with the libraries of the installed bot runner, started as a child process. */
  Optional<Path> libraries() {
    return pathOf(lib);
  }

  void setLib(String lib) {
    this.lib = lib;
  }

  /** The directory with the socket directories of the runners that something else starts. */
  Optional<Path> socketsDirectory() {
    return pathOf(sockets);
  }

  void setSockets(String sockets) {
    this.sockets = sockets;
  }

  private static Optional<Path> pathOf(String value) {
    return Optional.ofNullable(value).filter(set -> !set.isEmpty()).map(Path::of);
  }
}
