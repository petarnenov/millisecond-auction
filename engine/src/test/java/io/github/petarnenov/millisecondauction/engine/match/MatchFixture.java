package io.github.petarnenov.millisecondauction.engine.match;

import io.github.petarnenov.millisecondauction.engine.bot.Bid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.job.IntRange;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.job.JobStreamSettings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.LongStream;

/** Named match settings; by default one job arrives in round 1 and no fee is charged. */
final class MatchFixture {
  static final long SEED = 42;
  static final JobId FIRST_JOB = new JobId(1);

  private int bots = 2;
  private int cores = 1;
  private int rounds = 3;
  private long credits = 100;
  private long reserve = 1;
  private ThinkingFeeRate rate = new ThinkingFeeRate(0, 1);
  private JobStreamSettings jobs = oneJob(2, 5, 10);
  private long seed = SEED;

  static MatchFixture match() {
    return new MatchFixture();
  }

  static JobStreamSettings oneJob(int size, int slack, int rewardPerSlice) {
    return new JobStreamSettings(1_000, only(size), only(slack), only(rewardPerSlice));
  }

  private static IntRange only(int value) {
    return new IntRange(value, value);
  }

  MatchFixture bots(int value) {
    bots = value;
    return this;
  }

  MatchFixture cores(int value) {
    cores = value;
    return this;
  }

  MatchFixture rounds(int value) {
    rounds = value;
    return this;
  }

  MatchFixture credits(long value) {
    credits = value;
    return this;
  }

  MatchFixture reserve(long value) {
    reserve = value;
    return this;
  }

  MatchFixture fee(long feeCredits, long instructions) {
    rate = new ThinkingFeeRate(feeCredits, instructions);
    return this;
  }

  MatchFixture jobs(JobStreamSettings value) {
    jobs = value;
    return this;
  }

  MatchFixture seed(long value) {
    seed = value;
    return this;
  }

  Match start() {
    return new Match(
        new MatchConfiguration(
            new MatchFormat(bots, cores, rounds, 10),
            new Economy(credits, reserve, rate),
            jobs,
            seed));
  }

  static Decision bids(long... pricesForTheFirstJob) {
    return thinkingBids(0, pricesForTheFirstJob);
  }

  static Decision thinkingBids(long instructions, long... pricesForTheFirstJob) {
    return new Decision.Bids(
        LongStream.of(pricesForTheFirstJob).mapToObj(price -> new Bid(FIRST_JOB, price)).toList(),
        instructions);
  }

  static Decision bids(Bid... bids) {
    return new Decision.Bids(Arrays.asList(bids), 0);
  }

  static Decision thinking(long instructions) {
    return new Decision.Bids(List.of(), instructions);
  }

  static Decision idle() {
    return thinking(0);
  }

  static BotId seat(int number) {
    return new BotId(number);
  }

  static BotRoundResult of(RoundResult result, int bot) {
    return result.bots().stream()
        .filter(entry -> entry.bot().equals(seat(bot)))
        .findFirst()
        .orElseThrow();
  }

  /** Answers every view from a script and records what the engine showed. */
  static final class ScriptedPort implements DecisionPort {
    final List<List<BotView>> calls = new ArrayList<>();
    private final Function<BotView, Decision> script;

    ScriptedPort(Function<BotView, Decision> script) {
      this.script = script;
    }

    @Override
    public Map<BotId, Decision> decide(List<BotView> views) {
      calls.add(List.copyOf(views));
      var answers = new LinkedHashMap<BotId, Decision>();
      views.forEach(view -> answers.put(view.bot(), script.apply(view)));
      return answers;
    }

    BotView view(int round, int bot) {
      return calls.stream()
          .flatMap(List::stream)
          .filter(view -> view.round() == round && view.bot().equals(seat(bot)))
          .findFirst()
          .orElseThrow();
    }
  }

  static ScriptedPort port(Function<BotView, Decision> script) {
    return new ScriptedPort(script);
  }

  /** Each seat in order gives its decision in every round. */
  static ScriptedPort seats(Decision... decisions) {
    return port(view -> decisions[view.bot().number() - 1]);
  }
}
