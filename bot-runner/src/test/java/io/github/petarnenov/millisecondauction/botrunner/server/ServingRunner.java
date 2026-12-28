package io.github.petarnenov.millisecondauction.botrunner.server;

import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** A server that serves on its own thread, and the connections made to it. */
final class ServingRunner implements AutoCloseable {

  private static final long DEADLINE_SECONDS = 60;

  private final Path directory;
  private final ServerSocketChannel listener;
  private final FutureTask<Void> serving;
  private final Thread acceptor;
  private final List<SocketChannel> clients = new ArrayList<>();

  ServingRunner(RunnerServer server) throws IOException {
    // A socket path is short by nature, unlike the temporary directory of the tests.
    directory = Files.createTempDirectory(Path.of("/tmp"), "mab-");
    listener = RunnerServer.listen(directory.resolve("s").toString());
    serving =
        new FutureTask<>(() -> {
          server.serve(listener);
          return null;
        });
    acceptor = Thread.ofPlatform().name("acceptor").start(serving);
  }

  SocketChannel connect() throws IOException {
    SocketChannel client = SocketChannel.open(address());
    clients.add(client);
    return client;
  }

  Thread acceptor() {
    return acceptor;
  }

  void closeListener() throws IOException {
    listener.close();
  }

  void awaitEndOfServe() throws InterruptedException, ExecutionException, TimeoutException {
    serving.get(DEADLINE_SECONDS, TimeUnit.SECONDS);
  }

  private UnixDomainSocketAddress address() {
    return UnixDomainSocketAddress.of(directory.resolve("s"));
  }

  @Override
  public void close() throws IOException {
    for (SocketChannel client : clients) {
      client.close();
    }
    listener.close();
    try {
      awaitEndOfServe();
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    } catch (ExecutionException | TimeoutException failed) {
      throw new IOException("the server did not end", failed);
    } finally {
      Files.deleteIfExists(directory.resolve("s"));
      Files.delete(directory);
    }
  }
}
