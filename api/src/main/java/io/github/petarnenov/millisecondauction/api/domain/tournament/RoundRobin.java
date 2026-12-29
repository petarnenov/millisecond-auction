package io.github.petarnenov.millisecondauction.api.domain.tournament;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** The circle method: every participant meets every other one once, at most once in a round. */
final class RoundRobin {

  /** Two participants by their index, the earlier one first. */
  record Pairing(int first, int second) {}

  private RoundRobin() {}

  static List<List<Pairing>> rounds(int participants) {
    // An odd number gets an empty place; whoever meets it rests in that round.
    int places = participants + participants % 2;
    return IntStream.range(0, places - 1)
        .mapToObj(round -> pairingsOf(round, places, participants))
        .toList();
  }

  private static List<Pairing> pairingsOf(int round, int places, int participants) {
    List<Pairing> pairings = new ArrayList<>(places / 2);
    for (int place = 0; place < places / 2; place++) {
      int one = occupantOf(place, round, places);
      int other = occupantOf(places - 1 - place, round, places);
      if (Math.max(one, other) < participants) {
        pairings.add(new Pairing(Math.min(one, other), Math.max(one, other)));
      }
    }
    return List.copyOf(pairings);
  }

  // The first place stays; the others move one step around the circle in every round.
  private static int occupantOf(int place, int round, int places) {
    return place == 0 ? 0 : 1 + (place - 1 + round) % (places - 1);
  }
}
