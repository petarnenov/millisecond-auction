package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;

record MeteredResult(StrategyResult result, long countAtStop) {}
