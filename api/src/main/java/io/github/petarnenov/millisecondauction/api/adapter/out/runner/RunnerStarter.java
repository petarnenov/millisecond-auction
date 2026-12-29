package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import java.io.IOException;

public interface RunnerStarter {

  /** Returns a runner that is ready, or leaves nothing behind. */
  Runner start() throws IOException, InterruptedException;
}
