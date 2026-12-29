package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.api.application.store.UsesStore;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import jakarta.inject.Singleton;
import java.util.List;

@Singleton
public class ListStrategies {

  private final StrategyStore store;

  ListStrategies(StrategyStore store) {
    this.store = store;
  }

  @UsesStore
  public List<StrategyVersion> list() {
    return store.latestVersions();
  }
}
