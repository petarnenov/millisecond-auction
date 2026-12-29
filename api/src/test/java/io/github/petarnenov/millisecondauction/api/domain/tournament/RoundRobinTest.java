package io.github.petarnenov.millisecondauction.api.domain.tournament;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Who meets whom in a round-robin of 2 to 8 participants. */
class RoundRobinTest {

  @ParameterizedTest
  @ValueSource(ints = {2, 3, 4, 5, 6, 7, 8})
  void letsEveryPairMeetExactlyOnce(int participants) {
    var met = pairingsOf(participants);

    var everyPair =
        IntStream.range(0, participants)
            .boxed()
            .flatMap(first ->
                IntStream.range(first + 1, participants)
                    .mapToObj(second -> new RoundRobin.Pairing(first, second)))
            .toList();
    assertEquals(participants * (participants - 1) / 2, met.size());
    assertEquals(new HashSet<>(everyPair), new HashSet<>(met));
  }

  @ParameterizedTest
  @ValueSource(ints = {2, 3, 4, 5, 6, 7, 8})
  void letsNobodyPlayTwiceInARound(int participants) {
    for (var round : RoundRobin.rounds(participants)) {
      var playing = new ArrayList<Integer>();
      round.forEach(pairing -> playing.addAll(List.of(pairing.first(), pairing.second())));

      assertEquals(new HashSet<>(playing).size(), playing.size(), round.toString());
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {2, 3, 4, 5, 6, 7, 8})
  void namesTheEarlierParticipantFirst(int participants) {
    pairingsOf(participants)
        .forEach(pairing -> assertTrue(pairing.first() < pairing.second(), pairing.toString()));
  }

  private static List<RoundRobin.Pairing> pairingsOf(int participants) {
    return RoundRobin.rounds(participants).stream().flatMap(List::stream).toList();
  }
}
