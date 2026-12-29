package io.github.petarnenov.millisecondauction.api.application.strategy;

import io.github.petarnenov.millisecondauction.api.domain.strategy.HouseBot;
import io.github.petarnenov.millisecondauction.api.domain.strategy.StrategyCode;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import io.github.petarnenov.millisecondauction.engine.match.BotRoundResult;
import io.github.petarnenov.millisecondauction.engine.match.Economy;
import io.github.petarnenov.millisecondauction.engine.match.Match;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import io.github.petarnenov.millisecondauction.engine.match.RoundResult;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import jakarta.inject.Singleton;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/** Plays a few rounds of a real match with the submitted code against a house bot. */
@Singleton
public class ValidateStrategy {

  private static final BotId SUBMITTED = new BotId(1);
  private static final BotId OPPONENT = new BotId(2);

  private static final MatchConfiguration TRIAL =
      new MatchConfiguration(
          new MatchFormat(2, 4, 5, 10),
          // No thinking fee: its rate is still an open decision.
          new Economy(1_000, 1, new ThinkingFeeRate(0, 1)),
          new JobStreamSettings(1, new IntRange(2, 6), new IntRange(2, 8), new IntRange(5, 20)),
          1);

  private final TrialPorts trialPorts;
  // The safety stop kills the shared runner process, so a parallel trial would lose its answer.
  private final Lock oneAtATime = new ReentrantLock();

  ValidateStrategy(TrialPorts trialPorts) {
    this.trialPorts = trialPorts;
  }

  public ValidationResult validate(StrategyCode code) {
    oneAtATime.lock();
    try {
      return trial(code);
    } catch (MatchVoidedException voided) {
      throw new ValidationUnavailableException(voided);
    } finally {
      oneAtATime.unlock();
    }
  }

  private ValidationResult trial(StrategyCode code) {
    TrialPort port =
        trialPorts.open(Map.of(SUBMITTED, code.source(), OPPONENT, HouseBot.GREEDY.source()));
    Match match = new Match(TRIAL);
    int answered = 0;
    while (!match.isFinished()) {
      RoundResult round = match.playRound(port);
      Optional<BotRoundResult> submitted = submittedIn(round);
      // A bankrupt bot has left the match, which the rules allow.
      if (submitted.isEmpty()) {
        break;
      }
      Optional<ValidationProblem.Code> problem = problemOf(submitted.get(), port);
      if (problem.isPresent()) {
        return ValidationResult.failed(new ValidationProblem(problem.get(), round.round()));
      }
      answered++;
    }
    return ValidationResult.passed(answered);
  }

  private static Optional<BotRoundResult> submittedIn(RoundResult round) {
    return round.bots().stream().filter(result -> result.bot().equals(SUBMITTED)).findFirst();
  }

  // The runner knows more reasons than the engine; only the engine knows that it refused bids.
  private static Optional<ValidationProblem.Code> problemOf(BotRoundResult result, TrialPort port) {
    return port.failureOf(SUBMITTED)
        .map(ValidationProblem.Code::of)
        .or(() -> result.failure().map(ValidationProblem.Code::of));
  }
}
