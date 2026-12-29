package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.job.OpenJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyBid;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.util.List;

/** Translates between the engine and the strategy contract. */
final class EngineTranslation {

  private EngineTranslation() {}

  /** An amount that a script cannot hold exactly voids the match. */
  static StrategyInput input(BotView view, StrategyMemory memory) {
    requireExactInScript(view.credits());
    view.lastClearingPrice().ifPresent(EngineTranslation::requireExactInScript);
    return new StrategyInput(
        view.round(),
        view.credits(),
        view.cores(),
        view.jobs().stream().map(EngineTranslation::job).toList(),
        view.lastClearingPrice(),
        memory);
  }

  static Decision decision(StrategyResult result) {
    return switch (result) {
      case StrategyResult.Decided decided -> bids(decided);
      case StrategyResult.Failed failed ->
          new Decision.Failed(failure(failed.reason()), failed.executedStatements());
    };
  }

  private static StrategyJob job(OpenJob open) {
    requireExactInScript(open.job().reward());
    return new StrategyJob(
        open.job().id().number(), open.remaining(), open.job().deadline(), open.job().reward());
  }

  private static void requireExactInScript(long amount) {
    if (amount > StrategyInput.MAX_SAFE_INTEGER) {
      throw new MatchVoidedException();
    }
  }

  // The engine cannot name a job below 1, so such a bid makes the whole answer invalid.
  private static Decision bids(StrategyResult.Decided decided) {
    if (decided.bids().stream().anyMatch(bid -> bid.jobId() < 1)) {
      return new Decision.Failed(DecisionFailure.INVALID_OUTPUT, decided.executedStatements());
    }
    List<Bid> bids = decided.bids().stream().map(EngineTranslation::bid).toList();
    return new Decision.Bids(bids, decided.executedStatements());
  }

  private static Bid bid(StrategyBid bid) {
    return new Bid(new JobId(bid.jobId()), bid.price());
  }

  private static DecisionFailure failure(StrategyFailure reason) {
    return switch (reason) {
      case INVALID_OUTPUT -> DecisionFailure.INVALID_OUTPUT;
      case EXCEPTION, SYNTAX_ERROR, MISSING_DECIDE -> DecisionFailure.EXCEPTION;
      case LIMIT_EXCEEDED -> DecisionFailure.LIMIT_EXCEEDED;
    };
  }
}
