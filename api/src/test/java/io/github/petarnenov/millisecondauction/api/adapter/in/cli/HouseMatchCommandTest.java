package io.github.petarnenov.millisecondauction.api.adapter.in.cli;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.api.application.match.DecisionPorts;
import io.github.petarnenov.millisecondauction.api.application.match.PlayHouseMatch;
import io.github.petarnenov.millisecondauction.engine.bot.BotView;
import io.github.petarnenov.millisecondauction.engine.bot.Decision;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionPort;
import io.github.petarnenov.millisecondauction.engine.bot.MatchVoidedException;
import io.github.petarnenov.millisecondauction.engine.event.EventLogSerializer;
import io.github.petarnenov.millisecondauction.engine.match.ThinkingFeeRate;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class HouseMatchCommandTest {

  private static final DecisionPort BIDS_NOTHING =
      views ->
          views.stream()
              .collect(Collectors.toMap(BotView::bot, view -> new Decision.Bids(List.of(), 10)));

  private final ByteArrayOutputStream output = new ByteArrayOutputStream();
  private final ByteArrayOutputStream errors = new ByteArrayOutputStream();

  @Test
  void printsExactlyTheSerializedLog() {
    DecisionPorts ports = strategies -> BIDS_NOTHING;
    var log = new PlayHouseMatch(ports).play(7, new ThinkingFeeRate(1, 50));

    int exitCode = command(ports, output).run("7", "1/50");

    assertEquals(0, exitCode);
    assertArrayEquals(new EventLogSerializer().serialize(log), output.toByteArray());
    assertEquals("", errors.toString(UTF_8));
  }

  @Test
  void printsOnlyTheFixedTextForAVoidMatch() {
    var cause =
        new IOException("/Users/someone/run/s on bot-host.example: Connection refused (errno 61)");
    DecisionPorts ports =
        strategies ->
            views -> {
              throw new MatchVoidedException(cause);
            };

    int exitCode = command(ports, output).run("7", "1/50");

    assertEquals(1, exitCode);
    assertEquals("", output.toString(UTF_8));
    assertEquals(
        "house match: the match is void, there is no result" + System.lineSeparator(),
        errors.toString(UTF_8));
  }

  @Test
  void doesNotSucceedWhenTheLogCannotBeWritten() {
    var broken =
        new OutputStream() {
          @Override
          public void write(int oneByte) throws IOException {
            throw new IOException("broken pipe");
          }
        };
    var command = command(strategies -> BIDS_NOTHING, broken);

    assertThrows(IllegalStateException.class, () -> command.run("7", "1/50"));
  }

  private HouseMatchCommand command(DecisionPorts ports, OutputStream target) {
    return new HouseMatchCommand(
        new PlayHouseMatch(ports), new PrintStream(target), new PrintStream(errors, true, UTF_8));
  }
}
