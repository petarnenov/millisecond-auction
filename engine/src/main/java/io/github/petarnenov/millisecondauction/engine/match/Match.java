package io.github.petarnenov.millisecondauction.engine.match;

import io.github.petarnenov.millisecondauction.engine.auction.Auction;
import io.github.petarnenov.millisecondauction.engine.auction.AuctionResult;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.job.JobStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public final class Match {
  private final MatchConfiguration configuration;
  private final Random random;
  private final JobStream jobStream;
  private final Auction auction;
  private final List<Participant> participants;
  private OptionalLong lastClearingPrice = OptionalLong.empty();
  private int roundsPlayed;

  public Match(MatchConfiguration configuration) {
    MatchFormat format = configuration.format();
    Economy economy = configuration.economy();
    this.configuration = configuration;
    this.random = new Random(configuration.seed());
    // All jobs are drawn before the first tie draw, so bids cannot change the job stream.
    this.jobStream = JobStream.draw(configuration.jobs(), format.rounds(), random);
    this.auction = new Auction(format.cores(), economy.reservePrice());
    this.participants =
        IntStream.rangeClosed(1, format.bots())
            .mapToObj(seat -> new Participant(new BotId(seat), economy.startingCredits()))
            .toList();
  }

  public RoundResult playRound(DecisionPort port) {
    if (isFinished()) {
      throw new IllegalStateException("All rounds of the match are played");
    }
    int round = roundsPlayed + 1;
    List<Participant> active = activeParticipants();
    deliverJob(round, active);
    Map<Participant, Participant.Submission> submissions = collect(port, round, active);
    AuctionResult outcome =
        auction.clear(
            submissions.values().stream().flatMap(each -> each.bids().stream()).toList(), random);
    List<BotRoundResult> results =
        submissions.entrySet().stream()
            .map(entry -> entry.getKey().settle(round, outcome, entry.getValue()))
            .toList();
    lastClearingPrice = OptionalLong.of(outcome.clearingPrice());
    roundsPlayed = round;
    return new RoundResult(round, outcome, results);
  }

  public boolean isFinished() {
    return roundsPlayed == configuration.format().rounds();
  }

  /** Returns the winners in seat order, none when every bot is bankrupt. */
  public Set<BotId> winners() {
    if (!isFinished()) {
      throw new IllegalStateException("The match has rounds left to play");
    }
    List<Participant> solvent = activeParticipants();
    long most = solvent.stream().mapToLong(Participant::credits).max().orElse(0);
    Set<BotId> winners =
        solvent.stream()
            .filter(participant -> participant.credits() == most)
            .map(Participant::id)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    return Collections.unmodifiableSet(winners);
  }

  private List<Participant> activeParticipants() {
    return participants.stream().filter(participant -> !participant.isBankrupt()).toList();
  }

  private void deliverJob(int round, List<Participant> active) {
    jobStream
        .arrivingIn(round)
        .ifPresent(job -> active.forEach(participant -> participant.receive(job)));
  }

  private Map<Participant, Participant.Submission> collect(
      DecisionPort port, int round, List<Participant> active) {
    Map<BotId, Decision> decisions = askForDecisions(port, round, active);
    Map<Participant, Participant.Submission> submissions = new LinkedHashMap<>();
    for (Participant participant : active) {
      Decision decision = decisions.get(participant.id());
      if (decision == null) {
        throw new IllegalArgumentException("A decision is missing for an active bot");
      }
      submissions.put(
          participant, participant.submit(decision, configuration.economy().thinkingFeeRate()));
    }
    return submissions;
  }

  private Map<BotId, Decision> askForDecisions(
      DecisionPort port, int round, List<Participant> active) {
    if (active.isEmpty()) {
      return Map.of();
    }
    int cores = configuration.format().cores();
    List<BotView> views =
        active.stream()
            .map(participant -> participant.view(round, cores, lastClearingPrice))
            .toList();
    return port.decide(views);
  }
}
