package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * A viewer on a plain socket, for what the client of the JDK cannot do: to leave what it is sent
 * unread, and to break the protocol.
 */
final class RawViewer implements AutoCloseable {

  static final int TEXT = 1;
  private static final int CLOSE = 8;
  private static final int FINAL_FRAGMENT = 0x80;
  private static final int MASKED = 0x80;
  private static final Duration DEADLINE = Duration.ofSeconds(30);
  private static final int SMALL_BUFFER = 4096;

  private final Socket socket;

  private RawViewer(Socket socket) {
    this.socket = socket;
  }

  static RawViewer connect(URI address) {
    try {
      var socket = new Socket();
      // Little room for unread events, so that the server soon has to wait.
      socket.setReceiveBufferSize(SMALL_BUFFER);
      socket.setSoTimeout((int) DEADLINE.toMillis());
      socket.connect(new InetSocketAddress(address.getHost(), address.getPort()));
      var viewer = new RawViewer(socket);
      viewer.upgrade(address);
      return viewer;
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void upgrade(URI address) throws IOException {
    var request =
        "GET "
            + address.getRawPath()
            + " HTTP/1.1\r\nHost: "
            + address.getAuthority()
            + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: "
            + Base64.getEncoder().encodeToString(new byte[16])
            + "\r\nSec-WebSocket-Version: 13\r\n\r\n";
    socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
    var head = new StringBuilder();
    while (head.indexOf("\r\n\r\n") < 0) {
      int next = socket.getInputStream().read();
      assertTrue(next >= 0, "the server ended the handshake: " + head);
      head.append((char) next);
    }
    assertTrue(head.toString().startsWith("HTTP/1.1 101"), head.toString());
  }

  /** The header of a frame with this length, and no payload. */
  void sendHeader(int opcode, boolean masked, long length) {
    var header = ByteBuffer.allocate(14);
    header.put((byte) (FINAL_FRAGMENT | opcode));
    int mask = masked ? MASKED : 0;
    if (length < 126) {
      header.put((byte) (mask | (int) length));
    } else {
      header.put((byte) (mask | 127)).putLong(length);
    }
    if (masked) {
      header.putInt(0);
    }
    try {
      OutputStream output = socket.getOutputStream();
      output.write(header.array(), 0, header.position());
      output.flush();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /** Reads over the messages up to the close frame and returns its code. */
  int awaitCloseCode() {
    try {
      var input = new DataInputStream(socket.getInputStream());
      while (true) {
        int opcode = input.readUnsignedByte() & 0x0F;
        long length = input.readUnsignedByte();
        if (length == 126) {
          length = input.readUnsignedShort();
        } else if (length == 127) {
          length = input.readLong();
        }
        byte[] payload = input.readNBytes(Math.toIntExact(length));
        if (opcode == CLOSE) {
          return ByteBuffer.wrap(payload).getShort();
        }
      }
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  @Override
  public void close() {
    try {
      socket.close();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}
