package io.github.petarnenov.millisecondauction.engine.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JobStreamTest {
  private static final long SEED = 42;
  private static final int ROUNDS = 10;
  private static final JobStreamSettings SETTINGS =
      new JobStreamSettings(3, new IntRange(1, 4), new IntRange(0, 5), new IntRange(5, 20));

  private static List<Optional<Job>> arrivals(JobStreamSettings settings, int rounds, long seed) {
    var stream = JobStream.draw(settings, rounds, new Random(seed));
    return IntStream.rangeClosed(1, rounds).mapToObj(stream::arrivingIn).toList();
  }

  private static Optional<Job> job(int id, int size, int deadline, long reward) {
    return Optional.of(new Job(new JobId(id), size, deadline, reward));
  }

  @Test
  void theSameSeedGivesTheSameJobs() {
    assertEquals(arrivals(SETTINGS, ROUNDS, SEED), arrivals(SETTINGS, ROUNDS, SEED));
  }

  @Test
  void pinsTheJobsOfOneSeed() {
    var none = Optional.<Job>empty();
    var expected =
        List.of(
            job(1, 3, 6, 45),
            none,
            none,
            job(2, 1, 4, 20),
            none,
            none,
            job(3, 2, 10, 30),
            none,
            none,
            job(4, 1, 12, 12));
    assertEquals(expected, arrivals(SETTINGS, ROUNDS, SEED));
  }

  @Test
  void drawsSizeSlackAndRewardInsideTheRanges() {
    var settings =
        new JobStreamSettings(1, new IntRange(2, 3), new IntRange(1, 2), new IntRange(10, 10));
    var stream = JobStream.draw(settings, 100, new Random(SEED));
    for (int round = 1; round <= 100; round++) {
      var job = stream.arrivingIn(round).orElseThrow();
      int slack = job.deadline() - round - job.size() + 1;
      assertTrue(job.size() >= 2 && job.size() <= 3, job::toString);
      assertTrue(slack >= 1 && slack <= 2, job::toString);
      assertEquals(job.size() * 10L, job.reward());
    }
  }

  @Test
  void multipliesSizeAndRewardPerSliceAsLong() {
    var hundredThousand = new IntRange(100_000, 100_000);
    var settings = new JobStreamSettings(1, hundredThousand, new IntRange(0, 0), hundredThousand);
    var job = JobStream.draw(settings, 1, new Random(SEED)).arrivingIn(1).orElseThrow();
    assertEquals(10_000_000_000L, job.reward());
  }

  @Test
  void failsWhenADeadlineDoesNotFitTheRoundNumbers() {
    var huge = new IntRange(Integer.MAX_VALUE - 1, Integer.MAX_VALUE - 1);
    var settings = new JobStreamSettings(1, huge, huge, new IntRange(0, 0));
    assertThrows(ArithmeticException.class, () -> JobStream.draw(settings, 1, new Random(SEED)));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejectsAnArrivalGapBelowOne(int gap) {
    var range = new IntRange(1, 1);
    assertThrows(
        IllegalArgumentException.class, () -> new JobStreamSettings(gap, range, range, range));
  }

  @Test
  void rejectsJobsWithoutASlice() {
    var range = new IntRange(1, 1);
    assertThrows(
        IllegalArgumentException.class,
        () -> new JobStreamSettings(1, new IntRange(0, 1), range, range));
  }
}
