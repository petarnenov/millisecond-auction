package io.github.petarnenov.millisecondauction.engine.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class JobTest {
  private static final Job JOB = new Job(new JobId(1), 3, 5, 30);

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void rejectsAJobNumberBelowOne(int number) {
    assertThrows(IllegalArgumentException.class, () -> new JobId(number));
  }

  @ParameterizedTest
  @CsvSource({"0, 1, 0", "1, 0, 0", "1, 1, -1"})
  void rejectsInvalidTerms(int size, int deadline, long reward) {
    assertThrows(
        IllegalArgumentException.class, () -> new Job(new JobId(1), size, deadline, reward));
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 4})
  void rejectsRemainingSlicesOutsideTheSize(int remaining) {
    assertThrows(IllegalArgumentException.class, () -> new OpenJob(JOB, remaining));
  }

  @Test
  void opensAJobWithAllSlicesRemaining() {
    assertEquals(new OpenJob(JOB, 3), OpenJob.of(JOB));
  }

  @Test
  void advancingLowersTheRemainingSlices() {
    assertEquals(1, OpenJob.of(JOB).advance(2).remaining());
  }

  @ParameterizedTest
  @CsvSource({"2, false", "3, true"})
  void isFinishedOnlyWithoutRemainingSlices(int slices, boolean finished) {
    assertEquals(finished, OpenJob.of(JOB).advance(slices).isFinished());
  }

  @Test
  void cannotAdvanceBeyondTheSize() {
    assertThrows(IllegalArgumentException.class, () -> OpenJob.of(JOB).advance(4));
  }
}
