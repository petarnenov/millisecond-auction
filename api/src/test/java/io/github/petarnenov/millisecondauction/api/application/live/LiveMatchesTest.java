package io.github.petarnenov.millisecondauction.api.application.live;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LiveMatchesTest {

  private final LiveMatches liveMatches = new LiveMatches();
  private final UUID first = new UUID(1, 1);
  private final UUID second = new UUID(2, 2);

  @Test
  void findsTheFeedOfEachOpenMatch() {
    var firstFeed = liveMatches.open(first);
    var secondFeed = liveMatches.open(second);

    assertSame(firstFeed, liveMatches.find(first).orElseThrow());
    assertSame(secondFeed, liveMatches.find(second).orElseThrow());
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void forgetsOnlyTheMatchThatEnded(boolean finished) {
    liveMatches.open(first);
    var secondFeed = liveMatches.open(second);

    end(first, finished);

    assertEquals(Optional.empty(), liveMatches.find(first));
    assertSame(secondFeed, liveMatches.find(second).orElseThrow());
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void ignoresTheEndOfAMatchItDoesNotHold(boolean finished) {
    assertDoesNotThrow(() -> end(first, finished));
  }

  private void end(UUID matchId, boolean finished) {
    if (finished) {
      liveMatches.finish(matchId);
    } else {
      liveMatches.abort(matchId);
    }
  }
}
