package io.github.petarnenov.millisecondauction.api.adapter.out.persistence.strategy;

import io.github.petarnenov.millisecondauction.api.application.strategy.StrategyStore;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyName;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyOrigin;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyVersion;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Singleton
final class JdbcStrategyStore implements StrategyStore {

  private final StrategyRepository strategies;
  private final StrategyVersionRepository versions;

  JdbcStrategyStore(StrategyRepository strategies, StrategyVersionRepository versions) {
    this.strategies = strategies;
    this.versions = versions;
  }

  @Override
  public void lock(StrategyName name, StrategyOrigin origin) {
    strategies.insertUnlessPresent(UUID.randomUUID(), name.value(), origin);
    strategies.lockByName(name.value());
  }

  @Override
  public Optional<StrategyCode> latestCode(StrategyName name) {
    return versions.latestCode(name.value()).map(StrategyCode::new);
  }

  @Override
  public Optional<StrategyCode> codeOf(UUID versionId) {
    return versions.codeOf(versionId).map(StrategyCode::new);
  }

  @Override
  public StrategyVersion append(StrategyName name, StrategyCode code) {
    StrategyRow strategy = strategies.getByName(name.value());
    int number = versions.latestNumber(strategy.id()) + 1;
    UUID versionId = UUID.randomUUID();
    versions.save(new StrategyVersionRow(versionId, strategy.id(), number, code.value()));
    return new StrategyVersion(strategy.id(), name, strategy.origin(), versionId, number);
  }

  @Override
  public List<StrategyVersion> latestVersions() {
    return strategies.latestVersions().stream().map(LatestVersionRow::version).toList();
  }
}
