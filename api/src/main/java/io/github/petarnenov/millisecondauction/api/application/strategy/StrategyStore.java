package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Keeps strategies and their versions. A stored version is never changed or removed. */
public interface StrategyStore {

  /**
   * Creates the strategy if the name is new, and holds it against other writers until the current
   * transaction ends. An existing strategy keeps its origin.
   */
  void lock(StrategyName name, StrategyOrigin origin);

  Optional<StrategyCode> latestCode(StrategyName name);

  /** The code of that very version. */
  Optional<StrategyCode> codeOf(UUID versionId);

  /** Adds the next version; the strategy has to be locked in the current transaction. */
  StrategyVersion append(StrategyName name, StrategyCode code);

  /** The latest version of every strategy, ordered by name. */
  List<StrategyVersion> latestVersions();
}
