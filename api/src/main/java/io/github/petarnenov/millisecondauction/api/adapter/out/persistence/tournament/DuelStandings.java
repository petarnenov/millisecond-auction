package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.tournament;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.standings.BotStanding;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;
import java.util.List;

/** The standings of a finished duel from its two stored seats. */
public final class DuelStandings {

  public record StoredSeat(long credits, boolean bankrupt) {}

  private DuelStandings() {}

  public static Standings of(StoredSeat first, StoredSeat second) {
    return new Standings(List.of(standingOf(1, first), standingOf(2, second)));
  }

  private static BotStanding standingOf(int seat, StoredSeat stored) {
    return new BotStanding(new BotId(seat), stored.credits(), stored.bankrupt());
  }
}
