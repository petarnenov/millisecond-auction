package io.github.petarnenov.millisecondauction.engine.bot;

import io.github.petarnenov.millisecondauction.engine.job.OpenJob;
import java.util.List;
import java.util.OptionalLong;

/** Everything a bot is allowed to see in one round. */
public record BotView(
    BotId bot,
    int round,
    long credits,
    int cores,
    List<OpenJob> jobs,
    OptionalLong lastClearingPrice) {
  public BotView {
    jobs = List.copyOf(jobs);
  }
}
