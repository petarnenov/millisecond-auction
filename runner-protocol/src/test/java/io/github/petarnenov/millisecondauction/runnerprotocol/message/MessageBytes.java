package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Builds and alters the bytes of a message. */
final class MessageBytes {

  interface Writer {
    void writeTo(DataOutputStream out) throws IOException;
  }

  private MessageBytes() {}

  static byte[] of(Writer writer) throws IOException {
    var bytes = new ByteArrayOutputStream();
    try (var out = new DataOutputStream(bytes)) {
      writer.writeTo(out);
    }
    return bytes.toByteArray();
  }

  static DataInputStream input(byte[] message) {
    return new DataInputStream(new ByteArrayInputStream(message));
  }

  static byte[] withInt(byte[] message, int offset, int value) {
    byte[] altered = message.clone();
    ByteBuffer.wrap(altered).putInt(offset, value);
    return altered;
  }
}
