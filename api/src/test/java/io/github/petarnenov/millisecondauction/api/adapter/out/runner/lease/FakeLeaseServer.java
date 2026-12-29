package io.github.petarnenov.millisecondauction.api.adapter.out.runner.lease;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** The runner's side of a lease socket, driven step by step by a test. */
final class FakeLeaseServer implements AutoCloseable {

  private final ServerSocketChannel listener;

  FakeLeaseServer(Path socket) throws IOException {
    listener = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
    listener.bind(UnixDomainSocketAddress.of(socket));
  }

  SocketChannel accept() throws IOException {
    return listener.accept();
  }

  static void send(SocketChannel connection, String text) throws IOException {
    ByteBuffer bytes = StandardCharsets.US_ASCII.encode(text);
    while (bytes.hasRemaining()) {
      connection.write(bytes);
    }
  }

  /** Returns once the other side has ended the connection. */
  static void awaitEnd(SocketChannel connection) throws IOException {
    while (connection.read(ByteBuffer.allocate(64)) >= 0) {
      // Whatever it sends is of no interest.
    }
  }

  @Override
  public void close() throws IOException {
    listener.close();
  }
}
