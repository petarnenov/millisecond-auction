package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Keeps matches and their event logs. Only a running match changes its status. */
public interface MatchStore {

  void insert(ScheduledMatch match);

  /** Returns false, and changes nothing, unless the match is running. */
  boolean markFinished(UUID matchId);

  /** Returns false, and changes nothing, unless the match is running. */
  boolean markVoid(UUID matchId);

  /** Returns how many matches were running. */
  long markEveryRunningMatchVoid();

  void appendEvents(EventLog log);

  void recordStandings(UUID matchId, Standings standings);

  Optional<MatchReport> find(UUID matchId);

  Optional<MatchStatus> statusOf(UUID matchId);

  /** The stored lines from that sequence number on, in order, without their line ends. */
  List<String> eventLines(UUID matchId, long fromSequence);
}
