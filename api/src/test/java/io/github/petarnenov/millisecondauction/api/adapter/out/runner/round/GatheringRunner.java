package io.github.petarnenov.millisecondauction.api.adapter.out.runner.round;

import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RunnerHandshake;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A process that speaks the protocol and answers no call of a round before it holds all of them. A
 * strategy source is the number its bot bids. The answers follow the order of these numbers, or the
 * reverse one, and each is taken before the next is written. The last answer of the first round
 * waits for the file "release" in the gate directory.
 */
final class GatheringRunner {

  private record Call(SocketChannel channel, long price) {}

  private GatheringRunner() {}

  public static void main(String[] args) throws IOException, InterruptedException {
    int calls = Integer.parseInt(args[0]);
    boolean reversed = args[1].equals("reversed");
    Path gate = Path.of(args[2]);
    ProcessHandle.current()
        .parent()
        .ifPresent(parent -> parent.onExit().thenRun(() -> Runtime.getRuntime().halt(0)));
    try (ServerSocketChannel listener = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
      listener.bind(UnixDomainSocketAddress.of(args[3]));
      System.out.println(RunnerHandshake.READY_LINE);
      System.out.flush();
      while (true) {
        answerInOrder(gather(listener, calls), reversed, gate);
      }
    }
  }

  private static List<Call> gather(ServerSocketChannel listener, int count) throws IOException {
    List<Call> calls = new ArrayList<>();
    while (calls.size() < count) {
      SocketChannel channel = listener.accept();
      var request = new DataInputStream(Channels.newInputStream(channel));
      var source = RequestCodec.read(request, StrategyLimits.DEFAULT).source();
      calls.add(new Call(channel, Long.parseLong(source.code())));
    }
    return calls;
  }

  private static void answerInOrder(List<Call> calls, boolean reversed, Path gate)
      throws IOException, InterruptedException {
    Comparator<Call> byPrice = Comparator.comparingLong(Call::price);
    calls.sort(reversed ? byPrice.reversed() : byPrice);
    for (Call call : calls) {
      if (call == calls.getLast()) {
        awaitRelease(gate);
      }
      try (SocketChannel channel = call.channel()) {
        channel.write(ByteBuffer.wrap(bidOf(call.price())));
        // Ends when the port has taken the answer and closed the connection.
        channel.read(ByteBuffer.allocate(1));
      }
    }
  }

  private static void awaitRelease(Path gate) throws IOException, InterruptedException {
    Path held = gate.resolve("held");
    if (!Files.exists(held)) {
      Files.createFile(held);
    }
    while (!Files.exists(gate.resolve("release"))) {
      Thread.sleep(10);
    }
  }

  private static byte[] bidOf(long price) throws IOException {
    var bytes = new ByteArrayOutputStream();
    var out = new DataOutputStream(bytes);
    out.writeByte(2);
    out.writeByte(1);
    out.writeInt(1);
    out.writeInt(1);
    out.writeLong(price);
    out.writeInt(0);
    out.writeLong(1);
    return bytes.toByteArray();
  }
}
