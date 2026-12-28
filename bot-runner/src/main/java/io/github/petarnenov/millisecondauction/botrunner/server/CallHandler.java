package io.github.petarnenov.millisecondauction.botrunner.server;

import io.github.petarnenov.millisecondauction.botrunner.sandbox.StrategySandbox;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.DecisionRequest;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.RequestCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.message.ResponseCodec;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;

/** Serves the one call of a connection. A call that fails gets no response. */
final class CallHandler {

  private final StrategySandbox sandbox;

  CallHandler(StrategySandbox sandbox) {
    this.sandbox = sandbox;
  }

  void handle(SocketChannel connection) {
    try (connection;
        DataInputStream in =
            new DataInputStream(new BufferedInputStream(Channels.newInputStream(connection)));
        DataOutputStream out =
            new DataOutputStream(new BufferedOutputStream(Channels.newOutputStream(connection)))) {
      DecisionRequest request = RequestCodec.read(in, StrategyLimits.DEFAULT);
      ResponseCodec.write(decide(request), out);
      out.flush();
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      report(interrupted);
    } catch (Throwable failure) {
      // Whatever one call throws, errors included, the thread must stay able to serve the next one.
      report(failure);
    }
  }

  private StrategyResult decide(DecisionRequest request) throws InterruptedException {
    return sandbox.decide(request.source(), request.input(), request.limits());
  }

  // Only the class name: a message can hold text of the strategy, the engine or the system.
  private static void report(Throwable failure) {
    System.err.println("bot runner: a call failed: " + failure.getClass().getName());
  }
}
