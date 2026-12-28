package io.github.petarnenov.millisecondauction.engine.standings;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventPayload;
import io.github.petarnenov.millisecondauction.engine.event.MatchEvent;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/** The bots by credits, highest first, and by seat where the credits are equal. */
public record Standings(List<BotStanding> bots) {
  private static final Comparator<BotStanding> RANKING =
      Comparator.comparingLong(BotStanding::credits)
          .reversed()
          .thenComparingInt(standing -> standing.bot().number());

  public Standings {
    bots = bots.stream().sorted(RANKING).toList();
  }

  /** Reads the events only, so the start of a log gives the standings at that point. */
  public static Standings of(EventLog log) {
    Map<BotId, BotStanding> bots = openingStandings(log);
    log.events().forEach(event -> apply(event.payload(), bots));
    return new Standings(List.copyOf(bots.values()));
  }

  /** The solvent bots with the most credits, in seat order: the winners once the match is over. */
  public List<BotId> leaders() {
    List<BotStanding> solvent = bots.stream().filter(standing -> !standing.bankrupt()).toList();
    long most = solvent.stream().mapToLong(BotStanding::credits).max().orElse(0);
    return solvent.stream()
        .filter(standing -> standing.credits() == most)
        .map(BotStanding::bot)
        .toList();
  }

  private static Map<BotId, BotStanding> openingStandings(EventLog log) {
    if (log.events().stream().findFirst().map(MatchEvent::payload).orElse(null)
        instanceof EventPayload.MatchStarted started) {
      Map<BotId, BotStanding> bots = new LinkedHashMap<>();
      IntStream.rangeClosed(1, started.format().bots())
          .mapToObj(BotId::new)
          .forEach(bot -> bots.put(bot, new BotStanding(bot, started.startingCredits(), false)));
      return bots;
    }
    throw new IllegalArgumentException("Standings need a log that begins with MATCH_STARTED");
  }

  private static void apply(EventPayload payload, Map<BotId, BotStanding> bots) {
    switch (payload) {
      case EventPayload.BidWon(var bid, var paid) ->
          update(bots, bid.bot(), standing -> standing.spend(paid));
      case EventPayload.JobCompleted(var bot, var _, var reward) ->
          update(bots, bot, standing -> standing.earn(reward));
      case EventPayload.ThinkingFeeCharged(var bot, var fee) ->
          update(bots, bot, standing -> standing.spend(fee));
      case EventPayload.BotBankrupt(var bot) -> update(bots, bot, BotStanding::goBankrupt);
      case EventPayload.MatchStarted _,
          EventPayload.JobArrived _,
          EventPayload.BidSubmitted _,
          EventPayload.DecisionFailed _,
          EventPayload.ClearingPriceSet _,
          EventPayload.BidLost _,
          EventPayload.DeadlineMissed _,
          EventPayload.MatchEnded _ -> {}
    }
  }

  private static void update(
      Map<BotId, BotStanding> bots, BotId bot, UnaryOperator<BotStanding> change) {
    if (bots.computeIfPresent(bot, (_, standing) -> change.apply(standing)) == null) {
      throw new IllegalArgumentException("An event names a bot without a seat in the match");
    }
  }
}
