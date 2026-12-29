package io.github.petarnenov.millisecondauction.api.domain.tournament;

import io.github.petarnenov.millisecondauction.api.domain.match.MatchSetup;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;

/** What a player chooses for a tournament. The order of the participants is part of the input. */
public record TournamentSetup(
    List<UUID> strategyVersionIds, long seed, ThinkingFeeRate thinkingFee) {

  private static final int MIN_PARTICIPANTS = 2;
  private static final int MAX_PARTICIPANTS = 8;
  // Keeps a match seed within the whole numbers that a JavaScript client does not change.
  private static final int UNUSED_SEED_BITS = 11;

  public TournamentSetup {
    if (strategyVersionIds == null || strategyVersionIds.stream().anyMatch(Objects::isNull)) {
      throw new InvalidTournamentException("a strategy version is missing");
    }
    strategyVersionIds = List.copyOf(strategyVersionIds);
    if (strategyVersionIds.size() < MIN_PARTICIPANTS
        || strategyVersionIds.size() > MAX_PARTICIPANTS) {
      throw new InvalidTournamentException("the number of participants is out of range");
    }
    if (new HashSet<>(strategyVersionIds).size() != strategyVersionIds.size()) {
      throw new InvalidTournamentException("a strategy version takes part twice");
    }
    MatchSetup.requireSafeSeed(seed);
    Objects.requireNonNull(thinkingFee, "thinkingFee");
  }

  /** The duels of the schedule in the order of play, the same for the same setup. */
  public List<MatchSetup> matchSetups() {
    Random seeds = new Random(seed);
    return RoundRobin.rounds(strategyVersionIds.size()).stream()
        .flatMap(List::stream)
        .map(pairing -> duel(pairing, seeds.nextLong() >>> UNUSED_SEED_BITS))
        .toList();
  }

  private MatchSetup duel(RoundRobin.Pairing pairing, long matchSeed) {
    List<UUID> seats =
        List.of(strategyVersionIds.get(pairing.first()), strategyVersionIds.get(pairing.second()));
    return new MatchSetup(seats, matchSeed, thinkingFee);
  }
}
