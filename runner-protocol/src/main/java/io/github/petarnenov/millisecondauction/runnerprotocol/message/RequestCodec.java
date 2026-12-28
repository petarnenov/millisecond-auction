package io.github.petarnenov.millisecondauction.runnerprotocol.message;

import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyInput;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyJob;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategySource;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/** Writes and reads a request. The limits come first, because they bound the texts behind them. */
public final class RequestCodec {

  private static final int MAX_JOBS = 100_000;

  private RequestCodec() {}

  public static void write(DecisionRequest request, DataOutput out) throws IOException {
    out.writeByte(WireFormat.VERSION);
    writeLimits(request.limits(), out);
    WireText.write(request.source().code(), out);
    writeInput(request.input(), out);
  }

  /** Refuses limits above the ceiling before it reads any text they bound. */
  public static DecisionRequest read(DataInput in, StrategyLimits ceiling) throws IOException {
    WireFormat.requireVersion(in);
    try {
      StrategyLimits limits = readLimits(in);
      if (!limits.isWithin(ceiling)) {
        throw new MalformedMessageException("limits above the ceiling");
      }
      StrategySource source = new StrategySource(WireText.read(in, limits.sourceLength()));
      return new DecisionRequest(source, readInput(in, limits), limits);
    } catch (IllegalArgumentException illegal) {
      throw new MalformedMessageException("illegal value in a request", illegal);
    }
  }

  private static void writeLimits(StrategyLimits limits, DataOutput out) throws IOException {
    out.writeLong(limits.statements());
    out.writeLong(limits.allocatedBytes());
    out.writeInt(limits.callDepth());
    out.writeInt(limits.sourceLength());
    out.writeInt(limits.bidsLength());
    out.writeInt(limits.memoryLength());
  }

  private static StrategyLimits readLimits(DataInput in) throws IOException {
    return new StrategyLimits(
        in.readLong(), in.readLong(), in.readInt(), in.readInt(), in.readInt(), in.readInt());
  }

  private static void writeInput(StrategyInput input, DataOutput out) throws IOException {
    out.writeInt(input.round());
    out.writeLong(input.credits());
    out.writeInt(input.cores());
    writeJobs(input.jobs(), out);
    writeAmount(input.lastClearingPrice(), out);
    WireText.write(input.memory().json(), out);
  }

  private static StrategyInput readInput(DataInput in, StrategyLimits limits) throws IOException {
    return new StrategyInput(
        in.readInt(),
        in.readLong(),
        in.readInt(),
        readJobs(in),
        readAmount(in),
        WireFormat.readMemory(in, limits));
  }

  private static void writeJobs(List<StrategyJob> jobs, DataOutput out) throws IOException {
    out.writeInt(jobs.size());
    for (StrategyJob job : jobs) {
      out.writeInt(job.id());
      out.writeInt(job.remaining());
      out.writeInt(job.deadline());
      out.writeLong(job.reward());
    }
  }

  private static List<StrategyJob> readJobs(DataInput in) throws IOException {
    int count = in.readInt();
    if (count < 0 || count > MAX_JOBS) {
      throw new MalformedMessageException("job count out of range");
    }
    List<StrategyJob> jobs = new ArrayList<>(count);
    for (int index = 0; index < count; index++) {
      jobs.add(new StrategyJob(in.readInt(), in.readInt(), in.readInt(), in.readLong()));
    }
    return jobs;
  }

  private static void writeAmount(OptionalLong amount, DataOutput out) throws IOException {
    out.writeBoolean(amount.isPresent());
    if (amount.isPresent()) {
      out.writeLong(amount.getAsLong());
    }
  }

  private static OptionalLong readAmount(DataInput in) throws IOException {
    return in.readBoolean() ? OptionalLong.of(in.readLong()) : OptionalLong.empty();
  }
}
