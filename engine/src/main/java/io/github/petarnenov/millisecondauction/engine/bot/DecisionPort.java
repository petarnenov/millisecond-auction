package io.github.petarnenov.millisecondauction.engine.bot;

import java.util.List;
import java.util.Map;

public interface DecisionPort {
  /** Returns one decision for every view, only when all of them are known. */
  Map<BotId, Decision> decide(List<BotView> views);
}
