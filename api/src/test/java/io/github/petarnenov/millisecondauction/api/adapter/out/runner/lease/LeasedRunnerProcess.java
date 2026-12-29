package io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease;

import io.github.petarnenov.millisecondauction.api.adapter.out.runner.RunnerWorkspace;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The installed runner in lease mode, started as the entry point of its image does and started
 * again when it ends, as its container is.
 */
public final class LeasedRunnerProcess implements AutoCloseable {

  private final Path directory;
  private Process current;
  private boolean stopped;

  public LeasedRunnerProcess(Path directory) {
    this.directory = directory;
    launch();
  }

  /** The process that was started last. */
  public synchronized ProcessHandle running() {
    return current.toHandle();
  }

  private synchronized void launch() {
    if (stopped) {
      return;
    }
    try {
      Files.createDirectories(directory);
      Path calls = directory.resolve("calls.sock");
      Path lease = directory.resolve("lease.sock");
      Files.deleteIfExists(calls);
      Files.deleteIfExists(lease);
      List<String> command = new ArrayList<>(RunnerWorkspace.botRunnerCommand());
      command.add(calls.toString());
      command.add(lease.toString());
      var builder =
          new ProcessBuilder(command)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD)
              .redirectError(ProcessBuilder.Redirect.INHERIT);
      builder.environment().clear();
      current = builder.start();
      current.onExit().thenRunAsync(this::launch);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  @Override
  public void close() {
    Process last;
    synchronized (this) {
      stopped = true;
      last = current;
    }
    last.destroyForcibly().onExit().join();
  }
}
