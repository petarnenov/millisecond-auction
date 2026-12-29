package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.micronaut.transaction.annotation.Transactional;
import jakarta.inject.Singleton;
import java.util.Optional;

/** Stores every house bot whose code differs from its latest stored version. */
@Singleton
public class PublishHouseBots {

  private final StrategyStore store;

  PublishHouseBots(StrategyStore store) {
    this.store = store;
  }

  @UsesStore
  @Transactional
  public void publish() {
    for (HouseBot bot : HouseBot.values()) {
      publish(bot.displayName(), new StrategyCode(bot.source().code()));
    }
  }

  private void publish(StrategyName name, StrategyCode code) {
    store.lock(name, StrategyOrigin.HOUSE);
    if (!store.latestCode(name).equals(Optional.of(code))) {
      store.append(name, code);
    }
  }
}
