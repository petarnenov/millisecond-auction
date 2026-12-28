package io.github.petarnenov.millisecondauction.engine.bot;

import java.util.List;
import java.util.Map;

public interface DecisionPort {
  /**
   * Returns one decision for every view, only when all of them are known.
   *
   * @throws MatchVoidedException when a decision cannot be known, which leaves the match without a
   *     result
   */
  Map<BotId, Decision> decide(List<BotView> views);
}
