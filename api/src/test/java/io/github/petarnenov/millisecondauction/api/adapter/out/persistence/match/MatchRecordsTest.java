package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.match;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.github.petarnenov.millisecondauction.api.application.match.MatchRecords;
import io.github.petarnenov.millisecondauction.api.application.strategy.ListStrategies;
import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.loop.MatchLoop;
import io.github.petarnenov.millisecondauction.engine.match.Economy;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** How a stored match ends, once and only once. */
@Timeout(value = 3, unit = TimeUnit.MINUTES)
class MatchRecordsTest {

  private static TestDatabase database;
  private static TestApi api;
  private static MatchRecords records;

  @BeforeAll
  static void start() {
    database = TestDatabase.create();
    api = TestApi.start(database);
    records = api.bean(MatchRecords.class);
  }

  @AfterAll
  static void stop() {
    api.close();
  }

  @Test
  void keepsAFinishedMatchWhenItIsVoidedOrFinishedAgain() throws SQLException {
    var id = open();
    records.finish(logOf(id));
    var stored = stored(id);

    records.markVoid(id);
    records.finish(logOf(id));
    records.voidInterrupted();

    assertEquals(stored, stored(id));
    assertEquals("FINISHED", stored.getFirst());
  }

  @Test
  void storesNoResultOfAVoidMatch() throws SQLException {
    var id = open();
    records.markVoid(id);

    records.finish(logOf(id));

    assertEquals(List.of("VOID", "0", "0"), stored(id));
  }

  private static UUID open() {
    var version = api.bean(ListStrategies.class).list().getFirst().versionId();
    var setup = new MatchSetup(Collections.nCopies(2, version), 1, new ThinkingFeeRate(0, 1));
    return records.open(setup).id().value();
  }

  // A log of the right match, of bots that never bid.
  private static EventLog logOf(UUID id) {
    var configuration =
        new MatchConfiguration(
            new MatchFormat(2, 1, 1, 10),
            new Economy(1_000, 1, new ThinkingFeeRate(0, 1)),
            new JobStreamSettings(1, new IntRange(1, 1), new IntRange(1, 1), new IntRange(5, 5)),
            1);
    var loop =
        new MatchLoop(views ->
            views.stream()
                .collect(Collectors.toMap(BotView::bot, view -> new Decision.Bids(List.of(), 1))));
    return loop.play(new MatchId(id), configuration);
  }

  private static List<String> stored(UUID id) throws SQLException {
    var status = "SELECT status FROM matches WHERE id = ?::uuid";
    var events = "SELECT count(*)::text FROM match_events WHERE match_id = ?::uuid";
    var standings = "SELECT count(credits)::text FROM match_seats WHERE match_id = ?::uuid";
    return List.of(
        database.column(status, id.toString()).getFirst(),
        database.column(events, id.toString()).getFirst(),
        database.column(standings, id.toString()).getFirst());
  }
}
