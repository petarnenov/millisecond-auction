package io.github.petarnenov.millisecondauction.engine.event;

import io.github.petarnenov.millisecondauction.engine.auction.SealedBid;
import io.github.petarnenov.millisecondauction.engine.bot.BotId;
import io.github.petarnenov.millisecondauction.engine.bot.DecisionFailure;
import io.github.petarnenov.millisecondauction.engine.job.Job;
import io.github.petarnenov.millisecondauction.engine.job.JobId;
import io.github.petarnenov.millisecondauction.engine.match.MatchFormat;
import java.util.List;

/** What happened. The match ID, the sequence number and the round are on {@link MatchEvent}. */
public sealed interface EventPayload {
  EventType type();

  private static void requireNotNegative(long value, String message) {
    if (value < 0) {
      throw new IllegalArgumentException(message);
    }
  }

  record MatchStarted(
      EngineVersion engineVersion, MatchFormat format, long startingCredits, long reservePrice)
      implements EventPayload {
    public MatchStarted {
      if (startingCredits < 1) {
        throw new IllegalArgumentException("A bot starts with at least one credit");
      }
      requireNotNegative(reservePrice, "A reserve price cannot be negative");
    }

    @Override
    public EventType type() {
      return EventType.MATCH_STARTED;
    }
  }

  record JobArrived(Job job) implements EventPayload {
    @Override
    public EventType type() {
      return EventType.JOB_ARRIVED;
    }
  }

  record BidSubmitted(SealedBid bid) implements EventPayload {
    @Override
    public EventType type() {
      return EventType.BID_SUBMITTED;
    }
  }

  record DecisionFailed(BotId bot, DecisionFailure reason) implements EventPayload {
    @Override
    public EventType type() {
      return EventType.DECISION_FAILED;
    }
  }

  record ClearingPriceSet(long price) implements EventPayload {
    public ClearingPriceSet {
      requireNotNegative(price, "A clearing price cannot be negative");
    }

    @Override
    public EventType type() {
      return EventType.CLEARING_PRICE_SET;
    }
  }

  record BidWon(SealedBid bid, long paid) implements EventPayload {
    public BidWon {
      requireNotNegative(paid, "A paid price cannot be negative");
    }

    @Override
    public EventType type() {
      return EventType.BID_WON;
    }
  }

  record BidLost(SealedBid bid) implements EventPayload {
    @Override
    public EventType type() {
      return EventType.BID_LOST;
    }
  }

  record JobCompleted(BotId bot, JobId job, long reward) implements EventPayload {
    public JobCompleted {
      requireNotNegative(reward, "A reward cannot be negative");
    }

    @Override
    public EventType type() {
      return EventType.JOB_COMPLETED;
    }
  }

  record DeadlineMissed(BotId bot, JobId job) implements EventPayload {
    @Override
    public EventType type() {
      return EventType.DEADLINE_MISSED;
    }
  }

  record ThinkingFeeCharged(BotId bot, long fee) implements EventPayload {
    public ThinkingFeeCharged {
      if (fee < 1) {
        throw new IllegalArgumentException("A charged fee is at least one credit");
      }
    }

    @Override
    public EventType type() {
      return EventType.THINKING_FEE_CHARGED;
    }
  }

  record BotBankrupt(BotId bot) implements EventPayload {
    @Override
    public EventType type() {
      return EventType.BOT_BANKRUPT;
    }
  }

  record MatchEnded(List<BotId> winners) implements EventPayload {
    public MatchEnded {
      winners = List.copyOf(winners);
    }

    @Override
    public EventType type() {
      return EventType.MATCH_ENDED;
    }
  }
}
