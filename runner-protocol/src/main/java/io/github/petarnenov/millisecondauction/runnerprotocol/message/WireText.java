package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Length-bounded text as UTF-16 code units, so that even a lone surrogate arrives unchanged. */
final class WireText {

  private WireText() {}

  static void write(String text, DataOutput out) throws IOException {
    out.writeInt(text.length());
    out.writeChars(text);
  }

  static String read(DataInput in, int maxLength) throws IOException {
    int length = in.readInt();
    if (length < 0 || length > maxLength) {
      throw new MalformedMessageException("text length out of range");
    }
    char[] text = new char[length];
    for (int index = 0; index < length; index++) {
      text[index] = in.readChar();
    }
    return new String(text);
  }
}
