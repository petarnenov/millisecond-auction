package io.github.petarnenov.millisecondauction.botrunner.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PoolSizeTest {

  private static final long MEGABYTE = 1L << 20;

  // Processor-bound, heap-bound and the smallest heap that fits one call.
  @ParameterizedTest
  @CsvSource({"4,16384,4", "16,1024,3", "16,1279,3", "16,1280,4", "8,512,1"})
  void fitsTheProcessorsAndTheHeap(int processors, long heapMegabytes, int threads) {
    assertEquals(new PoolSize(threads), PoolSize.of(processors, heapMegabytes * MEGABYTE));
  }

  @Test
  void refusesAHeapTooSmallForOneCall() {
    var refused =
        assertThrows(IllegalStateException.class, () -> PoolSize.of(8, 512 * MEGABYTE - 1));

    assertEquals("the bot runner needs at least 512 MB of heap", refused.getMessage());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void refusesAPoolWithoutAThread(int threads) {
    assertThrows(IllegalArgumentException.class, () -> new PoolSize(threads));
  }
}
