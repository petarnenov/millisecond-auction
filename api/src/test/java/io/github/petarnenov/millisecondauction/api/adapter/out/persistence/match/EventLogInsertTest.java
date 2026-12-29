package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EventLogInsertTest {

  private static final byte[] TWO_LINES =
      "{\"round\":1}\n{\"name\":\"ü\"}\n".getBytes(StandardCharsets.UTF_8);

  @Test
  void givesEveryLineWithoutItsEnd() {
    var lines = EventLogInsert.linesOf(TWO_LINES, 2);

    assertArrayEquals(new String[] {"{\"round\":1}", "{\"name\":\"ü\"}"}, lines);
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 3})
  void refusesALogWithAnotherNumberOfLinesThanEvents(int eventCount) {
    assertThrows(IllegalStateException.class, () -> EventLogInsert.linesOf(TWO_LINES, eventCount));
  }
}
