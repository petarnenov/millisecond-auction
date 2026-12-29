package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.application.live.LiveMatches;
import io.github.petarnenov.millisecondauction.api.application.live.MatchFeed;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/** Stores a match and hands it over to be played, without waiting for its end. */
@Singleton
public class StartMatch {

  /** The name of the executor that plays the matches. */
  public static final String EXECUTOR = "matches";

  private final MatchRecords records;
  private final PlayMatch playMatch;
  private final LiveMatches liveMatches;
  private final Executor executor;

  StartMatch(
      MatchRecords records,
      PlayMatch playMatch,
      LiveMatches liveMatches,
      @Named(EXECUTOR) Executor executor) {
    this.records = records;
    this.playMatch = playMatch;
    this.liveMatches = liveMatches;
    this.executor = executor;
  }

  public UUID start(MatchSetup setup) {
    // The match has to be committed before another thread can end it.
    ScheduledMatch match = records.open(setup);
    queue(match);
    return match.id().value();
  }

  /** Hands a stored and committed match over to be played. */
  public void queue(ScheduledMatch match) {
    // The feed is open before anyone learns the ID, so a waiting match can be watched.
    MatchFeed feed = liveMatches.open(match.id().value());
    try {
      executor.execute(() -> playMatch.play(match, feed));
    } catch (RejectedExecutionException rejected) {
      liveMatches.abort(match.id().value());
      throw rejected;
    }
  }
}
