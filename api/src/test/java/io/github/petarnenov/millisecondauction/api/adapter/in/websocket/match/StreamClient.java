package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/** A viewer that reads whatever it is sent, with the WebSocket client of the JDK. */
final class StreamClient implements WebSocket.Listener, AutoCloseable {

  /** How a connection ended; 1006 with no reason stands for one without a close frame. */
  record Closed(int code, String reason) {
    static final Closed COMPLETE = new Closed(1000, "COMPLETE");
    static final Closed DROPPED = new Closed(1006, "");
  }

  /** One text message and System.nanoTime at its arrival. */
  record Message(String text, long arrivedAt) {}

  private static final Duration DEADLINE = Duration.ofSeconds(60);

  private final HttpClient http = HttpClient.newHttpClient();
  private final Lock lock = new ReentrantLock();
  private final Condition changed = lock.newCondition();
  private final List<Message> messages = new ArrayList<>();
  private final StringBuilder parts = new StringBuilder();
  private final CompletableFuture<Closed> closed = new CompletableFuture<>();
  private WebSocket socket;

  static StreamClient connect(URI address) {
    var client = new StreamClient();
    client.socket = completed(client.http.newWebSocketBuilder().buildAsync(address, client));
    return client;
  }

  @Override
  public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
    long arrivedAt = System.nanoTime();
    parts.append(data);
    if (last) {
      signal(() -> messages.add(new Message(parts.toString(), arrivedAt)));
      parts.setLength(0);
    }
    webSocket.request(1);
    return null;
  }

  @Override
  public CompletionStage<?> onClose(WebSocket webSocket, int code, String reason) {
    signal(() -> closed.complete(new Closed(code, reason)));
    return null;
  }

  @Override
  public void onError(WebSocket webSocket, Throwable failure) {
    signal(() -> closed.complete(Closed.DROPPED));
  }

  /** Waits for at least this many messages and returns the first of them. */
  List<String> awaitLines(int count) {
    lock.lock();
    try {
      long left = DEADLINE.toNanos();
      while (messages.size() < count) {
        assertTrue(!closed.isDone(), "closed after " + messages.size() + " of " + count);
        assertTrue(left > 0, "only " + messages.size() + " of " + count + " arrived");
        left = changed.awaitNanos(left);
      }
      return lines().subList(0, count);
    } catch (InterruptedException interrupted) {
      throw new IllegalStateException("interrupted", interrupted);
    } finally {
      lock.unlock();
    }
  }

  Closed awaitClose() {
    return completed(closed);
  }

  boolean isOpen() {
    return !closed.isDone();
  }

  List<Message> messages() {
    lock.lock();
    try {
      return List.copyOf(messages);
    } finally {
      lock.unlock();
    }
  }

  List<String> lines() {
    return messages().stream().map(Message::text).toList();
  }

  void send(String text) {
    completed(socket.sendText(text, true));
  }

  /** Ends the connection without a closing handshake, like a lost network. */
  void drop() {
    socket.abort();
  }

  @Override
  public void close() {
    socket.abort();
    http.shutdownNow();
  }

  private void signal(Runnable change) {
    lock.lock();
    try {
      change.run();
      changed.signalAll();
    } finally {
      lock.unlock();
    }
  }

  private static <T> T completed(CompletableFuture<T> future) {
    try {
      return future.get(DEADLINE.toSeconds(), TimeUnit.SECONDS);
    } catch (ExecutionException | TimeoutException failure) {
      throw new AssertionError("the connection did not answer", failure);
    } catch (InterruptedException interrupted) {
      throw new IllegalStateException("interrupted", interrupted);
    }
  }
}
