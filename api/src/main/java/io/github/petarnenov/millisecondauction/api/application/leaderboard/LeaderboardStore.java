package io.github.petarnenov.millisecondauction.api.application.leaderboard;

import io.github.petarnenov.millisecondauction.api.domain.leaderboard.RatedDuel;
import java.util.List;

/** Reads what the ratings follow from. */
public interface LeaderboardStore {

  /**
   * The finished matches of the tournaments without a running match, by the number of the
   * tournament and the order of play, all as of one moment.
   */
  List<RatedDuel> scoredDuels();
}
