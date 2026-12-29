package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;
import java.util.UUID;

@Singleton
public class FindMatch {

  private final MatchStore matches;

  FindMatch(MatchStore matches) {
    this.matches = matches;
  }

  @UsesStore
  @Transactional
  public MatchReport find(UUID matchId) {
    return matches.find(matchId).orElseThrow(UnknownMatchException::new);
  }
}
