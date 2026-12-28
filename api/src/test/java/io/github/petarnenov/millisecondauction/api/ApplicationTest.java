package io.github.petarnenov.millisecondauction.api;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.micronaut.runtime.EmbeddedApplication;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import org.junit.jupiter.api.Test;

@MicronautTest
class ApplicationTest {

  @Test
  void startsTheServer(EmbeddedApplication<?> application) {
    assertTrue(application.isRunning());
  }
}
