package io.github.petarnenov.millisecondauction.api;

import io.micronaut.runtime.Micronaut;

public final class Application {

  private Application() {}

  public static void main(String[] args) {
    Micronaut.run(Application.class, args);
  }
}
