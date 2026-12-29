package io.github.petarnenov.millisecondauction.api.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.slf4j.LoggerFactory;

/** What this process writes to its console while the capture is open, the log included. */
public final class LogCapture implements AutoCloseable {

  private final PrintStream out = System.out;
  private final PrintStream err = System.err;
  private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
  private final String openingLine = "capture-" + UUID.randomUUID();

  public LogCapture() {
    System.setOut(tee(out));
    System.setErr(tee(err));
    LoggerFactory.getLogger(LogCapture.class).info(openingLine);
  }

  private PrintStream tee(PrintStream console) {
    OutputStream both =
        new FilterOutputStream(console) {
          @Override
          public void write(int value) throws IOException {
            captured.write(value);
            out.write(value);
          }
        };
    return new PrintStream(both, true, StandardCharsets.UTF_8);
  }

  /** Fails when the capture does not see the log, so that no absence passes by mistake. */
  public String text() {
    String text = captured.toString(StandardCharsets.UTF_8);
    assertTrue(text.contains(openingLine), "the capture does not see the log");
    return text;
  }

  @Override
  public void close() {
    System.setOut(out);
    System.setErr(err);
  }
}
