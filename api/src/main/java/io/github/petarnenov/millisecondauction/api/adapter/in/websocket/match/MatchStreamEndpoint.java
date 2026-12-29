package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import io.micronaut.http.HttpRequest;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.websocket.WebSocketSession;
import io.micronaut.websocket.annotation.OnClose;
import io.micronaut.websocket.annotation.OnError;
import io.micronaut.websocket.annotation.OnMessage;
import io.micronaut.websocket.annotation.OnOpen;
import io.micronaut.websocket.annotation.ServerWebSocket;
import jakarta.inject.Named;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The events of a match, one text message each, from the sequence number in {@code from} on. The
 * handlers run on the event loop, so each viewer is served on a virtual thread of its own.
 */
@ServerWebSocket("/ws/matches/{id}")
class MatchStreamEndpoint {

  private static final Logger LOG = LoggerFactory.getLogger(MatchStreamEndpoint.class);
  private static final String VIEWER = "viewer";

  private final MatchStreamSender sender;
  private final ExecutorService viewers;

  MatchStreamEndpoint(
      MatchStreamSender sender, @Named(TaskExecutors.VIRTUAL) ExecutorService viewers) {
    this.sender = sender;
    this.viewers = viewers;
  }

  @OnOpen
  void open(String id, HttpRequest<?> request, WebSocketSession session) {
    // Read as text: a failed conversion by the framework would answer with its own words.
    String from = request.getParameters().get("from");
    session.put(VIEWER, viewers.submit(() -> sender.send(session, id, from)));
  }

  // The framework requires a message handler; a viewer has nothing to say.
  @OnMessage
  void ignore(String message) {}

  @OnClose
  void close(WebSocketSession session) {
    session.get(VIEWER, Future.class).ifPresent(viewer -> viewer.cancel(true));
  }

  @OnError
  void fail(WebSocketSession session, Throwable failure) {
    logConnectionFailure(failure);
    session.close(StreamCloseReasons.INTERNAL_ERROR);
  }

  private static void logConnectionFailure(Throwable failure) {
    if (failure instanceof IOException) {
      LOG.debug("A match stream connection was lost", failure);
    } else {
      LOG.warn("A match stream connection failed", failure);
    }
  }
}
