package io.github.petarnenov.millisecondauction.botrunner.sandbox;

import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.assertMemory;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decide;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.decided;
import static io.github.petarnenov.millisecondauction.botrunner.sandbox.SandboxTestSupport.fixture;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.petarnenov.millisecondauction.botrunner.strategy.StrategyFailure;
import io.github.petarnenov.millisecondauction.botrunner.strategy.StrategyResult;
import io.github.petarnenov.millisecondauction.botrunner.strategy.StrategySource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(value = 2, unit = TimeUnit.MINUTES)
class SandboxEscapeTest {

  @AutoClose
  private static final StrategySandbox SANDBOX = new StrategySandbox(SandboxLimits.DEFAULT);

  private static final int HOST_NAME_LOOKUPS = 9 * 3;
  private static final String MODULE_PATH = "MODULE_PATH";

  // A strategy may use only the ECMAScript built-ins without clocks, randomness and finalization,
  // and sees the engine's own "arguments", which must stay empty.
  private static final String GLOBALS =
      """
      AggregateError Array ArrayBuffer BigInt BigInt64Array BigUint64Array Boolean DataView Error \
      EvalError Float16Array Float32Array Float64Array Function Infinity Int16Array Int32Array \
      Int8Array Iterator JSON \
      Map Math NaN Number Object Promise Proxy RangeError ReferenceError Reflect RegExp Set String \
      Symbol SyntaxError TypeError URIError Uint16Array Uint32Array Uint8Array Uint8ClampedArray \
      WeakMap WeakSet decodeURI decodeURIComponent encodeURI encodeURIComponent escape eval \
      arguments globalThis isFinite isNaN parseFloat parseInt undefined unescape\
      """;

  private static final String MATH_PROPERTIES =
      """
      E LN10 LN2 LOG10E LOG2E PI SQRT1_2 SQRT2 abs acos acosh asin asinh atan atan2 atanh cbrt \
      ceil clz32 cos cosh exp expm1 f16round floor fround hypot imul log log10 log1p log2 max min pow \
      round sign sin sinh sqrt tan tanh trunc\
      """;

  @Test
  void findsNoHostNameDirectlyOrThroughGeneratedCode() throws InterruptedException {
    String allUndefined =
        Collections.nCopies(HOST_NAME_LOOKUPS, "\"undefined\"").stream()
            .collect(Collectors.joining(",", "[", "]"));

    assertMemory(SANDBOX, allUndefined, fixture("escape/host-names"));
  }

  @Test
  void refusesAStaticImportOfAModuleFile(@TempDir Path directory)
      throws IOException, InterruptedException {
    var strategy = importingAModuleFile("escape/static-import", directory);

    assertEquals(
        new StrategyResult.Failed(StrategyFailure.EXCEPTION, 0), decide(SANDBOX, strategy));
  }

  @Test
  void refusesADynamicImportOfAModuleFile(@TempDir Path directory)
      throws IOException, InterruptedException {
    var strategy = importingAModuleFile("escape/dynamic-import", directory);

    assertMemory(SANDBOX, "[\"refused\"]", strategy);
  }

  @Test
  void offersOnlyTheExpectedGlobalsAndMathProperties() throws InterruptedException {
    String expected =
        "{\"globals\":"
            + jsonArray(GLOBALS)
            + ",\"math\":"
            + jsonArray(MATH_PROPERTIES)
            + ",\"arguments\":[]}";

    assertMemory(SANDBOX, expected, fixture("escape/global-names"));
  }

  @Test
  void ignoresTheLocaleOfTheHost() throws InterruptedException {
    var hostLocale = Locale.getDefault();
    Locale.setDefault(Locale.forLanguageTag("tr-TR"));
    try {
      assertMemory(SANDBOX, "[\"1234.5\",\"i\"]", fixture("escape/locale"));
    } finally {
      Locale.setDefault(hostLocale);
    }
  }

  @Test
  void keepsNoChangedBuiltInOrGlobalForTheNextCall() throws InterruptedException {
    decided(SANDBOX, fixture("escape/pollute"));

    assertMemory(SANDBOX, "[\"undefined\",\"undefined\",2,1,\"1\"]", fixture("escape/inspect"));
  }

  /** The fixture importing a valid module, so only the denied file access can refuse it. */
  private static StrategySource importingAModuleFile(String name, Path directory)
      throws IOException {
    Path module = Files.writeString(directory.resolve("module.mjs"), "export default 1;");
    String code = fixture(name).code();
    return new StrategySource(code.replace(MODULE_PATH, module.toAbsolutePath().toString()));
  }

  private static String jsonArray(String names) {
    return Stream.of(names.split("\\s+"))
        .sorted()
        .map(name -> "\"" + name + "\"")
        .collect(Collectors.joining(",", "[", "]"));
  }
}
