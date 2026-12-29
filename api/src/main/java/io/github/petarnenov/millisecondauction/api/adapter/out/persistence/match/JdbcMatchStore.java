package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import io.github.petarnenov.millisecondauction.api.application.match.MatchStore;
import io.github.petarnenov.millisecondauction.api.application.match.ScheduledMatch;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchReport;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchStatus;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.standings.BotStanding;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Singleton
final class JdbcMatchStore implements MatchStore {

  private final MatchRepository matches;
  private final MatchSeatRepository seats;
  private final MatchEventRepository events;
  private final EventLogInsert eventLogInsert;

  JdbcMatchStore(
      MatchRepository matches,
      MatchSeatRepository seats,
      MatchEventRepository events,
      EventLogInsert eventLogInsert) {
    this.matches = matches;
    this.seats = seats;
    this.events = events;
    this.eventLogInsert = eventLogInsert;
  }

  @Override
  public void insert(ScheduledMatch match) {
    matches.save(MatchRow.running(match));
    int seat = 1;
    for (UUID versionId : match.setup().strategyVersionIds()) {
      seats.insert(match.id().value(), seat++, versionId);
    }
  }

  @Override
  public boolean markFinished(UUID matchId) {
    return matches.updateToFinished(matchId) == 1;
  }

  @Override
  public boolean markVoid(UUID matchId) {
    return matches.updateToVoid(matchId) == 1;
  }

  @Override
  public long markEveryRunningMatchVoid() {
    return matches.updateEveryRunningToVoid();
  }

  @Override
  public void appendEvents(EventLog log) {
    eventLogInsert.insert(log);
  }

  @Override
  public void recordStandings(UUID matchId, Standings standings) {
    for (BotStanding standing : standings.bots()) {
      seats.updateStanding(
          matchId, standing.bot().number(), standing.credits(), standing.bankrupt());
    }
  }

  @Override
  public Optional<MatchReport> find(UUID matchId) {
    return matches
        .findById(matchId)
        .map(row ->
            new MatchReport(matchId, row.status(), placesOf(row), seats.codeHashes(matchId)));
  }

  @Override
  public Optional<MatchStatus> statusOf(UUID matchId) {
    return matches.findById(matchId).map(MatchRow::status);
  }

  @Override
  public List<String> eventLines(UUID matchId, long fromSequence) {
    return events.lines(matchId, fromSequence);
  }

  private List<MatchReport.Place> placesOf(MatchRow match) {
    if (match.status() != MatchStatus.FINISHED) {
      return List.of();
    }
    Map<BotId, MatchSeatRow> bySeat =
        seats.findByMatchId(match.id()).stream()
            .collect(Collectors.toMap(row -> new BotId(row.seat()), Function.identity()));
    return standingsOf(bySeat).bots().stream()
        .map(standing ->
            new MatchReport.Place(standing, bySeat.get(standing.bot()).strategyVersionId()))
        .toList();
  }

  private static Standings standingsOf(Map<BotId, MatchSeatRow> bySeat) {
    return new Standings(
        bySeat.entrySet().stream()
            .map(seat ->
                new BotStanding(
                    seat.getKey(), seat.getValue().credits(), seat.getValue().bankrupt()))
            .toList());
  }
}
