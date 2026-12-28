package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RunnerHandshakeTest {

  @Test
  void keepsTheReadyLineBothSidesAgreedOn() {
    assertEquals("READY", RunnerHandshake.READY_LINE);
  }
}
