package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.ResponseCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.file.Path;

/** One request and one response over a connection of their own to the socket of a runner. */
record RunnerCall(Path socket) {

  StrategyResult exchange(DecisionRequest request) throws IOException {
    try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(socket));
        DataOutputStream out =
            new DataOutputStream(new BufferedOutputStream(Channels.newOutputStream(channel)));
        DataInputStream in =
            new DataInputStream(new BufferedInputStream(Channels.newInputStream(channel)))) {
      RequestCodec.write(request, out);
      out.flush();
      return ResponseCodec.read(in, request.limits());
    }
  }
}
