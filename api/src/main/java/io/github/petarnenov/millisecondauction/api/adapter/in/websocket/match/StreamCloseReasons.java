package io.github.petarnenov.millisecondauction.api.adapter.in.websocket.match;

import io.github.petarnenov.millisecondauction.api.application.live.FeedAbortedException;
import io.github.petarnenov.millisecondauction.api.application.match.EventsUnavailableException;
import io.github.petarnenov.millisecondauction.api.application.match.UnknownMatchException;
import io.github.petarnenov.millisecondauction.api.application.store.StoreUnavailableException;
import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.micronaut.websocket.CloseReason;

/** How a match stream is closed: a code and a fixed text, never the text of a failure. */
final class StreamCloseReasons {

  static final CloseReason COMPLETE = new CloseReason(1000, "COMPLETE");
  static final CloseReason INTERNAL_ERROR = new CloseReason(1011, "INTERNAL_ERROR");

  private static final CloseReason STORE_UNAVAILABLE = new CloseReason(1013, "STORE_UNAVAILABLE");
  private static final CloseReason INVALID_REQUEST = new CloseReason(4400, "INVALID_REQUEST");
  private static final CloseReason NOT_FOUND = new CloseReason(4404, "NOT_FOUND");
  private static final CloseReason EVENTS_UNAVAILABLE = new CloseReason(4409, "EVENTS_UNAVAILABLE");

  private StreamCloseReasons() {}

  static CloseReason of(Throwable failure) {
    return switch (failure) {
      case InvalidMatchException invalid -> INVALID_REQUEST;
      case UnknownMatchException unknown -> NOT_FOUND;
      case EventsUnavailableException unavailable -> EVENTS_UNAVAILABLE;
      case FeedAbortedException aborted -> EVENTS_UNAVAILABLE;
      case StoreUnavailableException lost -> STORE_UNAVAILABLE;
      default -> INTERNAL_ERROR;
    };
  }
}
