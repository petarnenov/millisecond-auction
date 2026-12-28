package io.github.petarnenov.millisecondauction.engine.auction;

import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.job.JobId;

public record SealedBid(BotId bot, JobId job, long price) {}
