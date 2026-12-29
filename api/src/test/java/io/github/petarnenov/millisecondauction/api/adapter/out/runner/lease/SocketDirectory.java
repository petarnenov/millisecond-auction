package io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/** A directory of its own for the sockets of one test. */
public record SocketDirectory(Path path) implements AutoCloseable {

  private static final String LEASE = "lease.sock";

  public static SocketDirectory create() {
    try {
      // A socket path is short by nature, unlike the temporary directory of the tests.
      return new SocketDirectory(Files.createTempDirectory(Path.of("/tmp"), "mab-"));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  Path lease() {
    return path.resolve(LEASE);
  }

  @Override
  public void close() throws IOException {
    try (Stream<Path> paths = Files.walk(path)) {
      for (Path entry : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(entry);
      }
    }
  }
}
