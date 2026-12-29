package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.HotSpotDiagnosticMXBean.ThreadDumpFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.locks.LockSupport;

/** The threads of this JVM that serve a viewer, virtual ones included, read from a thread dump. */
final class ViewerThreads {

  private static final Duration DEADLINE = Duration.ofSeconds(30);

  private ViewerThreads() {}

  static long count() {
    try {
      var directory = Files.createTempDirectory("viewer-threads");
      var dump = directory.resolve("threads.txt");
      ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class)
          .dumpThreads(dump.toString(), ThreadDumpFormat.TEXT_PLAIN);
      var text = Files.readString(dump);
      Files.delete(dump);
      Files.delete(directory);
      // A dump without the thread that takes it would pass for one without viewers.
      assertTrue(text.contains(ViewerThreads.class.getName()), "the thread dump cannot be read");
      return Arrays.stream(text.split("\\R\\s*\\R"))
          .filter(thread -> thread.contains(MatchStreamSender.class.getName() + ".send("))
          .count();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  static void await(long count) {
    var deadline = System.nanoTime() + DEADLINE.toNanos();
    for (long found = count(); found != count; found = count()) {
      assertTrue(System.nanoTime() < deadline, found + " viewer threads instead of " + count);
      LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
    }
  }
}
