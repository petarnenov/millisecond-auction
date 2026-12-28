package io.github.petarnenov.millisecondauction.engine.event;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * One JSON object on one line. Keys and texts are written as they are, so none may need escaping.
 */
final class JsonLine {
  private final StringBuilder fields = new StringBuilder();

  JsonLine number(String key, long value) {
    return field(key, Long.toString(value));
  }

  JsonLine text(String key, String value) {
    return field(key, '"' + value + '"');
  }

  JsonLine numbers(String key, IntStream values) {
    String elements = values.mapToObj(Integer::toString).collect(Collectors.joining(","));
    return field(key, '[' + elements + ']');
  }

  String end() {
    return "{" + fields + "}\n";
  }

  private JsonLine field(String key, String json) {
    if (!fields.isEmpty()) {
      fields.append(',');
    }
    fields.append('"').append(key).append("\":").append(json);
    return this;
  }
}
