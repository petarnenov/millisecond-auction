package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.HexFormat;

/** A process that speaks the protocol and answers every request with the given bytes. */
final class FakeRunner {

  private FakeRunner() {}

  public static void main(String[] args) throws IOException {
    byte[] answer = HexFormat.of().parseHex(args[0]);
    ProcessHandle.current()
        .parent()
        .ifPresent(parent -> parent.onExit().thenRun(() -> Runtime.getRuntime().halt(0)));
    try (ServerSocketChannel listener = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
      listener.bind(UnixDomainSocketAddress.of(args[1]));
      System.out.println(RunnerHandshake.READY_LINE);
      System.out.flush();
      while (true) {
        try (SocketChannel call = listener.accept()) {
          var request = new DataInputStream(Channels.newInputStream(call));
          RequestCodec.read(request, StrategyLimits.DEFAULT);
          call.write(ByteBuffer.wrap(answer));
        }
      }
    }
  }
}
