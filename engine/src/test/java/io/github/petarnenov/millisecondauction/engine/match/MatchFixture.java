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
public final class MatchFixture {
  public static final long SEED = 42;
  public static final JobId FIRST_JOB = new JobId(1);

  private int bots = 2;
  private int cores = 1;
  private int rounds = 3;
  private long credits = 100;
  private long reserve = 1;
  private ThinkingFeeRate rate = new ThinkingFeeRate(0, 1);
  private JobStreamSettings jobs = oneJob(2, 5, 10);
  private long seed = SEED;

  public static MatchFixture match() {
    return new MatchFixture();
  }

  public static JobStreamSettings oneJob(int size, int slack, int rewardPerSlice) {
    return jobsEvery(1_000, size, slack, rewardPerSlice);
  }

  public static JobStreamSettings jobsEvery(int rounds, int size, int slack, int rewardPerSlice) {
    return new JobStreamSettings(rounds, only(size), only(slack), only(rewardPerSlice));
  }

  private static IntRange only(int value) {
    return new IntRange(value, value);
  }

  public MatchFixture bots(int value) {
    bots = value;
    return this;
  }

  public MatchFixture cores(int value) {
    cores = value;
    return this;
  }

  public MatchFixture rounds(int value) {
    rounds = value;
    return this;
  }

  public MatchFixture credits(long value) {
    credits = value;
    return this;
  }

  public MatchFixture reserve(long value) {
    reserve = value;
    return this;
  }

  public MatchFixture fee(long feeCredits, long instructions) {
    rate = new ThinkingFeeRate(feeCredits, instructions);
    return this;
  }

  public MatchFixture jobs(JobStreamSettings value) {
    jobs = value;
    return this;
  }

  public MatchFixture seed(long value) {
    seed = value;
    return this;
  }

  Match start() {
    return new Match(configuration());
  }

  public MatchConfiguration configuration() {
    return new MatchConfiguration(
        new MatchFormat(bots, cores, rounds, 10), new Economy(credits, reserve, rate), jobs, seed);
  }

  public static Decision bids(long... pricesForTheFirstJob) {
    return thinkingBids(0, pricesForTheFirstJob);
  }

  public static Decision thinkingBids(long instructions, long... pricesForTheFirstJob) {
    return new Decision.Bids(
        LongStream.of(pricesForTheFirstJob).mapToObj(price -> new Bid(FIRST_JOB, price)).toList(),
        instructions);
  }

  public static Decision bids(Bid... bids) {
    return new Decision.Bids(Arrays.asList(bids), 0);
  }

  public static Decision thinking(long instructions) {
    return new Decision.Bids(List.of(), instructions);
  }

  public static Decision idle() {
    return thinking(0);
  }

  public static BotId seat(int number) {
    return new BotId(number);
  }

  static BotRoundResult of(RoundResult result, int bot) {
    return result.bots().stream()
        .filter(entry -> entry.bot().equals(seat(bot)))
        .findFirst()
        .orElseThrow();
  }

  /** Answers every view from a script and records what the engine showed. */
  public static final class ScriptedPort implements DecisionPort {
    public final List<List<BotView>> calls = new ArrayList<>();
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

    public BotView view(int round, int bot) {
      return calls.stream()
          .flatMap(List::stream)
          .filter(view -> view.round() == round && view.bot().equals(seat(bot)))
          .findFirst()
          .orElseThrow();
    }
  }

  public static ScriptedPort port(Function<BotView, Decision> script) {
    return new ScriptedPort(script);
  }

  /** Each seat in order gives its decision in every round. */
  public static ScriptedPort seats(Decision... decisions) {
    return port(view -> decisions[view.bot().number() - 1]);
  }
}
