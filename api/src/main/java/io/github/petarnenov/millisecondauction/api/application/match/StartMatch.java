package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import java.util.UUID;
import java.util.concurrent.Executor;

/** Stores a match and hands it over to be played, without waiting for its end. */
@Singleton
public class StartMatch {

  /** The name of the executor that plays the matches. */
  public static final String EXECUTOR = "matches";

  private final MatchRecords records;
  private final PlayMatch playMatch;
  private final Executor executor;

  StartMatch(MatchRecords records, PlayMatch playMatch, @Named(EXECUTOR) Executor executor) {
    this.records = records;
    this.playMatch = playMatch;
    this.executor = executor;
  }

  public UUID start(MatchSetup setup) {
    // The match has to be committed before another thread can end it.
    ScheduledMatch match = records.open(setup);
    executor.execute(() -> playMatch.play(match));
    return match.id().value();
  }
}
