package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.api.domain.strategy.InvalidStrategyException;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;

/** Saves code of a player as the next version of the strategy of that name. */
@Singleton
public class SaveStrategy {

  private final StrategyStore store;

  SaveStrategy(StrategyStore store) {
    this.store = store;
  }

  @UsesStore
  @Transactional
  public StrategyVersion save(StrategyName name, StrategyCode code) {
    if (code.exceedsSourceLimit()) {
      throw new InvalidStrategyException("code is longer than the limit");
    }
    if (HouseBot.isNameOfOne(name)) {
      throw new HouseStrategyException();
    }
    store.lock(name, StrategyOrigin.PLAYER);
    return store.append(name, code);
  }
}
