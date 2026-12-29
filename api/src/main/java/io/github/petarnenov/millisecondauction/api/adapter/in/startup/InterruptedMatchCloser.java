package io.github.petarnenov.millisecondauction.api.adapter.in.startup;

import io.github.petarnenov.millisecondauction.api.application.match.MatchRecords;
import io.micronaut.context.event.StartupEvent;
import io.micronaut.runtime.event.annotation.EventListener;
import jakarta.inject.Singleton;

/** Voids the matches that an earlier run of the API left running; nobody plays them any more. */
@Singleton
class InterruptedMatchCloser {

  private final MatchRecords records;

  InterruptedMatchCloser(MatchRecords records) {
    this.records = records;
  }

  @EventListener
  void close(StartupEvent event) {
    records.voidInterrupted();
  }
}
