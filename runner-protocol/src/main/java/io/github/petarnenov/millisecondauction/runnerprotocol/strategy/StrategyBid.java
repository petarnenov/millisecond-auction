package io.github.petarnenov.millisecondauction.runnerprotocol.strategy;

/** A bid as the strategy wrote it: unchecked, the engine judges it. */
public record StrategyBid(int jobId, long price) {}
