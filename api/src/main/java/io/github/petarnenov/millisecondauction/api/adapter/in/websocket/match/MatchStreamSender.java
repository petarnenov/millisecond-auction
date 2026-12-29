package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import io.github.petarnenov.millisecondauction.api.application.live.EventStream;
import io.github.petarnenov.millisecondauction.api.application.live.FeedAbortedException;
import io.github.petarnenov.millisecondauction.api.application.match.EventsUnavailableException;
import io.github.petarnenov.millisecondauction.api.application.match.UnknownMatchException;
import io.github.petarnenov.millisecondauction.api.application.match.WatchMatch;
import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.websocket.WebSocketSession;
import io.micronaut.websocket.exceptions.WebSocketSessionException;
import jakarta.inject.Singleton;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends one viewer the events of a match and closes its connection. It blocks, one line at a time,
 * so a slow viewer holds back nobody else.
 */
@Singleton
class MatchStreamSender {

  private static final Logger LOG = LoggerFactory.getLogger(MatchStreamSender.class);

  private final WatchMatch watchMatch;

  MatchStreamSender(WatchMatch watchMatch) {
    this.watchMatch = watchMatch;
  }

  void send(WebSocketSession session, String matchId, @Nullable String from) {
    try {
      sendAll(session, watchMatch.watch(matchIdOf(matchId), sequenceOf(from)));
      session.close(StreamCloseReasons.COMPLETE);
    } catch (InterruptedException closed) {
      // Only a closed connection interrupts a viewer, so nobody is left to tell.
      Thread.currentThread().interrupt();
    } catch (WebSocketSessionException closed) {
      LOG.debug("A viewer left while it was sent an event", closed);
    } catch (InvalidMatchException
        | UnknownMatchException
        | EventsUnavailableException
        | FeedAbortedException refusal) {
      session.close(StreamCloseReasons.of(refusal));
    } catch (RuntimeException | Error failure) {
      // The top of the viewer thread: nothing above would report it or close the connection.
      endFailedStream(session, failure);
    }
  }

  private static void endFailedStream(WebSocketSession session, Throwable failure) {
    if (session.isOpen()) {
      closeAsFailed(session, failure);
    } else {
      // Closing interrupts the viewer, which a read of the store reports as a failure of its own.
      LOG.debug("A viewer left before its stream ended", failure);
    }
  }

  private static void closeAsFailed(WebSocketSession session, Throwable failure) {
    LOG.error("A match stream failed", failure);
    session.close(StreamCloseReasons.of(failure));
  }

  private static void sendAll(WebSocketSession session, EventStream events)
      throws InterruptedException {
    for (Optional<String> line = events.next(); line.isPresent(); line = events.next()) {
      session.sendSync(line.get());
    }
  }

  private static UUID matchIdOf(String text) {
    try {
      return UUID.fromString(text);
    } catch (IllegalArgumentException invalid) {
      throw new InvalidMatchException("the match ID is not a UUID");
    }
  }

  private static long sequenceOf(@Nullable String from) {
    if (from == null) {
      return 1;
    }
    try {
      return Long.parseLong(from);
    } catch (NumberFormatException invalid) {
      throw new InvalidMatchException("from is not a sequence number");
    }
  }
}
