package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import java.io.DataInput;
import java.io.IOException;

/** What a request and a response have in common. */
final class WireFormat {

  static final int VERSION = 2;

  private WireFormat() {}

  static void requireVersion(DataInput in) throws IOException {
    if (in.readByte() != VERSION) {
      throw new MalformedMessageException("unknown protocol version");
    }
  }

  /** The empty memory is valid under every limit. */
  static StrategyMemory readMemory(DataInput in, StrategyLimits limits) throws IOException {
    int bound = Math.max(limits.memoryLength(), StrategyMemory.NONE.json().length());
    return new StrategyMemory(WireText.read(in, bound));
  }
}
