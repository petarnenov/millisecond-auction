package io.github.petarnenov.millisecondauction.engine.loop;

import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;

/** Told about each event of a match at the moment it is recorded, in the order of the log. */
@FunctionalInterface
public interface MatchObserver {

  /** Called on the thread that plays the match, which waits for the return. */
  void recorded(MatchEvent event);
}
