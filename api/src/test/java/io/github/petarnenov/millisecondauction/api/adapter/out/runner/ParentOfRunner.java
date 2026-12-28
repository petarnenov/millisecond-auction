package io.github.petarnenov.millisecondauction.api.adapter.out.runner;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * A parent process of its own for a runner: it starts the runner, prints its process number once it
 * is ready, and dies when its standard input ends.
 */
final class ParentOfRunner {

  private ParentOfRunner() {}

  public static void main(String[] runnerCommand) throws IOException {
    var runner =
        new ProcessBuilder(List.of(runnerCommand))
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start();
    runner.inputReader().readLine();
    System.out.println(runner.pid());
    System.out.flush();
    System.in.transferTo(OutputStream.nullOutputStream());
    Runtime.getRuntime().halt(0);
  }
}
