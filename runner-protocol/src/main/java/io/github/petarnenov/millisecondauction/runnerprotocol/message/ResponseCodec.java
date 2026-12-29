package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyBid;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyMemory;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyResult;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Writes and reads a response. The reader trusts nothing beyond the limits of the request. */
public final class ResponseCodec {

  private static final int DECIDED = 1;
  private static final int FAILED = 2;

  private static final int INVALID_OUTPUT = 1;
  private static final int EXCEPTION = 2;
  private static final int LIMIT_EXCEEDED = 3;
  private static final int SYNTAX_ERROR = 4;
  private static final int MISSING_DECIDE = 5;

  private ResponseCodec() {}

  public static void write(StrategyResult result, DataOutput out) throws IOException {
    out.writeByte(WireFormat.VERSION);
    switch (result) {
      case StrategyResult.Decided decided -> writeDecided(decided, out);
      case StrategyResult.Failed failed -> {
        out.writeByte(FAILED);
        out.writeByte(wireNumber(failed.reason()));
      }
    }
    out.writeLong(result.executedStatements());
  }

  public static StrategyResult read(DataInput in, StrategyLimits limits) throws IOException {
    WireFormat.requireVersion(in);
    return switch (in.readByte()) {
      case DECIDED -> readDecided(in, limits);
      case FAILED -> readFailed(in, limits);
      default -> throw new MalformedMessageException("unknown result kind");
    };
  }

  private static void writeDecided(StrategyResult.Decided decided, DataOutput out)
      throws IOException {
    out.writeByte(DECIDED);
    out.writeInt(decided.bids().size());
    for (StrategyBid bid : decided.bids()) {
      out.writeInt(bid.jobId());
      out.writeLong(bid.price());
    }
    WireText.write(decided.memory().json(), out);
  }

  private static StrategyResult readDecided(DataInput in, StrategyLimits limits)
      throws IOException {
    List<StrategyBid> bids = readBids(in, limits);
    StrategyMemory memory = WireFormat.readMemory(in, limits);
    return new StrategyResult.Decided(bids, memory, readStatements(in, limits));
  }

  private static StrategyResult readFailed(DataInput in, StrategyLimits limits) throws IOException {
    StrategyFailure reason = failureOf(in.readByte());
    return new StrategyResult.Failed(reason, readStatements(in, limits));
  }

  // Every bid takes more than one character of the bids text, so the text limit bounds the count.
  private static List<StrategyBid> readBids(DataInput in, StrategyLimits limits)
      throws IOException {
    int count = in.readInt();
    if (count < 0 || count > limits.bidsLength()) {
      throw new MalformedMessageException("bid count out of range");
    }
    List<StrategyBid> bids = new ArrayList<>(count);
    for (int index = 0; index < count; index++) {
      bids.add(new StrategyBid(in.readInt(), in.readLong()));
    }
    return bids;
  }

  private static long readStatements(DataInput in, StrategyLimits limits) throws IOException {
    long statements = in.readLong();
    if (statements < 0 || statements > limits.statements()) {
      throw new MalformedMessageException("statement count out of range");
    }
    return statements;
  }

  private static int wireNumber(StrategyFailure reason) {
    return switch (reason) {
      case INVALID_OUTPUT -> INVALID_OUTPUT;
      case EXCEPTION -> EXCEPTION;
      case LIMIT_EXCEEDED -> LIMIT_EXCEEDED;
      case SYNTAX_ERROR -> SYNTAX_ERROR;
      case MISSING_DECIDE -> MISSING_DECIDE;
    };
  }

  private static StrategyFailure failureOf(int wireNumber) throws MalformedMessageException {
    return switch (wireNumber) {
      case INVALID_OUTPUT -> StrategyFailure.INVALID_OUTPUT;
      case EXCEPTION -> StrategyFailure.EXCEPTION;
      case LIMIT_EXCEEDED -> StrategyFailure.LIMIT_EXCEEDED;
      case SYNTAX_ERROR -> StrategyFailure.SYNTAX_ERROR;
      case MISSING_DECIDE -> StrategyFailure.MISSING_DECIDE;
      default -> throw new MalformedMessageException("unknown failure reason");
    };
  }
}
