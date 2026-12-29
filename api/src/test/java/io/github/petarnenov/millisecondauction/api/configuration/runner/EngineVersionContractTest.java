package io.github.petarnenov.millisecondauction.api.configuration.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.engine.event.EngineVersion;
import io.github.petarnenov.millisecondauction.runnerprotocol.strategy.StrategyLimits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The script engine and the limits change counts and results, and so event logs. A change of either
 * needs a new engine version, and then new values here.
 */
class EngineVersionContractTest {

  private static final Pattern SCRIPT_ENGINE = Pattern.compile("js-language-(.+)\\.jar");

  @Test
  void tiesEngineVersionOneToTheScriptEngineAndTheStrategyLimits() throws IOException {
    assertEquals(new EngineVersion(1), EngineVersion.CURRENT);
    assertEquals(List.of("25.0.5.1"), installedScriptEngines());
    assertEquals(
        new StrategyLimits(100_000, 268_435_456, 1_000, 65_536, 16_384, 4_096),
        StrategyLimits.DEFAULT);
  }

  private static List<String> installedScriptEngines() throws IOException {
    try (var libraries = Files.list(Path.of(System.getProperty("botRunner.lib")))) {
      return libraries
          .map(library -> SCRIPT_ENGINE.matcher(library.getFileName().toString()))
          .filter(name -> name.matches())
          .map(name -> name.group(1))
          .toList();
    }
  }
}
