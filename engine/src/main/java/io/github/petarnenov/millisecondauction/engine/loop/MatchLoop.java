package io.github.petarnenov.millisecondauction.engine.loop;

import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.MatchId;
import io.github.petarnenov.millisecondauction.engine.match.Match;
import io.github.petarnenov.millisecondauction.engine.match.MatchConfiguration;
import io.github.petarnenov.millisecondauction.engine.standings.Standings;

/** Plays all rounds of a match and returns everything that happened as its event log. */
public final class MatchLoop {
  private final DecisionPort port;

  public MatchLoop(DecisionPort port) {
    this.port = port;
  }

  public EventLog play(MatchId id, MatchConfiguration configuration) {
    return play(id, configuration, event -> {});
  }

  public EventLog play(MatchId id, MatchConfiguration configuration, MatchObserver observer) {
    Match match = new Match(configuration);
    MatchRecorder recorder = new MatchRecorder(id, observer);
    recorder.start(configuration);
    while (!match.isFinished()) {
      recorder.record(match.playRound(port));
    }
    recorder.end(Standings.of(recorder.log()).leaders());
    return recorder.log();
  }
}
