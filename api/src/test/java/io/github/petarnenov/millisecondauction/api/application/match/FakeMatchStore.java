package io.github.petarnenov.millisecondauction.api.application.match;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** One match in memory, with what the use cases did to it. */
final class FakeMatchStore implements MatchStore {

  final List<String> calls = new ArrayList<>();
  MatchStatus status;
  RuntimeException finishFailure;
  RuntimeException voidFailure;
  boolean voidedByInterruptedThread;

  @Override
  public void insert(ScheduledMatch match) {
    calls.add("insert");
    status = MatchStatus.RUNNING;
  }

  @Override
  public boolean markFinished(UUID matchId) {
    calls.add("finished");
    if (finishFailure != null) {
      throw finishFailure;
    }
    return leaveRunningFor(MatchStatus.FINISHED);
  }

  @Override
  public boolean markVoid(UUID matchId) {
    calls.add("void");
    voidedByInterruptedThread = Thread.currentThread().isInterrupted();
    if (voidFailure != null) {
      throw voidFailure;
    }
    return leaveRunningFor(MatchStatus.VOID);
  }

  private boolean leaveRunningFor(MatchStatus end) {
    if (status != MatchStatus.RUNNING) {
      return false;
    }
    status = end;
    return true;
  }

  @Override
  public long markEveryRunningMatchVoid() {
    return leaveRunningFor(MatchStatus.VOID) ? 1 : 0;
  }

  @Override
  public void appendEvents(EventLog log) {
    calls.add("events");
  }

  @Override
  public void recordStandings(UUID matchId, Standings standings) {
    calls.add("standings");
  }

  @Override
  public Optional<MatchReport> find(UUID matchId) {
    return Optional.empty();
  }

  @Override
  public List<String> eventLines(UUID matchId, long fromSequence) {
    return List.of();
  }
}
