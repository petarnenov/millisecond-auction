package io.github.petarnenov.millisecondauction.api.adapter.in.cli;

import io.github.petarnenov.millisecondauction.api.application.match.PlayHouseMatch;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.engine.event.EventLog;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import java.io.PrintStream;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Prints the event log of a house match, or one fixed text that says why there is none. */
public final class HouseMatchCommand {

  private static final Logger LOG = LoggerFactory.getLogger(HouseMatchCommand.class);

  private static final int SUCCEEDED = 0;
  private static final int MATCH_VOID = 1;
  private static final int WRONG_USAGE = 2;

  private static final String USAGE_TEXT = "usage: house-match <seed> <credits>/<instructions>";
  private static final String VOID_TEXT = "house match: the match is void, there is no result";

  private final PlayHouseMatch playHouseMatch;
  private final PrintStream output;
  private final PrintStream errors;

  public HouseMatchCommand(PlayHouseMatch playHouseMatch, PrintStream output, PrintStream errors) {
    this.playHouseMatch = Objects.requireNonNull(playHouseMatch, "playHouseMatch");
    this.output = Objects.requireNonNull(output, "output");
    this.errors = Objects.requireNonNull(errors, "errors");
  }

  /** Returns the exit code of the process. */
  public int run(String... arguments) {
    Optional<HouseMatchArguments> parsed = HouseMatchArguments.parse(arguments);
    if (parsed.isEmpty()) {
      errors.println(USAGE_TEXT);
      return WRONG_USAGE;
    }
    return play(parsed.get());
  }

  private int play(HouseMatchArguments match) {
    try {
      print(playHouseMatch.play(match.seed(), match.thinkingFeeRate()));
      return SUCCEEDED;
    } catch (MatchVoidedException voided) {
      LOG.error("The house match is void", voided);
      errors.println(VOID_TEXT);
      return MATCH_VOID;
    }
  }

  private void print(EventLog log) {
    output.writeBytes(new EventLogSerializer().serialize(log));
    // A PrintStream swallows write failures, and a truncated log must not end as a success.
    if (output.checkError()) {
      throw new IllegalStateException("the event log was not written");
    }
  }
}
