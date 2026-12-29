package io.github.petarnenov.millisecondauction.api.application.live;

import java.util.Optional;

/** The position of one viewer in a feed. Only one thread reads a stream. */
public final class EventStream {

  private final MatchFeed feed;
  private long sequence;

  EventStream(MatchFeed feed, long sequence) {
    this.feed = feed;
    this.sequence = sequence;
  }

  /**
   * Gives the line at the position and moves past it, waiting until there is one. Empty means that
   * the stream is complete.
   *
   * @throws FeedAbortedException when the feed was aborted and every line it holds was read
   */
  public Optional<String> next() throws InterruptedException {
    Optional<String> line = feed.await(sequence);
    if (line.isPresent()) {
      sequence++;
    }
    return line;
  }
}
