package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import java.io.IOException;

/** The peer broke the message format. */
public final class MalformedMessageException extends IOException {
  private static final long serialVersionUID = 1L;

  MalformedMessageException(String reason) {
    super(reason);
  }

  MalformedMessageException(String reason, Throwable cause) {
    super(reason, cause);
  }
}
