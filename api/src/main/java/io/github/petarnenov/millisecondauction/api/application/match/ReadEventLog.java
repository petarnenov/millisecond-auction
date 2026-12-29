package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.domain.match.InvalidMatchException;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.UUID;

/** Reads the stored event log of a finished match. */
@Singleton
public class ReadEventLog {

  private final MatchStore matches;

  ReadEventLog(MatchStore matches) {
    this.matches = matches;
  }

  @UsesStore
  @Transactional
  public List<String> read(UUID matchId, long fromSequence) {
    if (fromSequence < 1) {
      throw new InvalidMatchException("a sequence number starts at 1");
    }
    MatchReport match = matches.find(matchId).orElseThrow(UnknownMatchException::new);
    if (match.status() != MatchStatus.FINISHED) {
      throw new EventsUnavailableException();
    }
    return matches.eventLines(matchId, fromSequence);
  }
}
