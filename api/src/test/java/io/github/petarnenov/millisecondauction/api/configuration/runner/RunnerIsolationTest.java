package io.github.petarnenov.millisecondauction.api.configuration.runner;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.petarnenov.millisecondauction.api.adapter.in.rest.TestApi;
import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The process that runs strategies gets nothing of the database. */
@Timeout(value = 2, unit = TimeUnit.MINUTES)
class RunnerIsolationTest {

  private static final String RUNNER_CLASS =
      "io.github.petarnenov.millisecondauction.botrunner.BotRunnerApplication";

  @Test
  void startsTheRunnerWithoutDatabaseSettingsAndEndsItWithTheContext()
      throws IOException, InterruptedException {
    var database = TestDatabase.create();
    ProcessHandle runner;
    try (var api = TestApi.start(database)) {
      api.validate("export function decide() { return { bids: [] }; }");
      runner = runner();

      var commandLine = processStatus("ww", runner.pid());
      var withEnvironment = processStatus("eww", runner.pid());

      // The control: the same query does show the environment of a process that has one.
      var own = processStatus("eww", ProcessHandle.current().pid());
      assertTrue(own.contains("PATH="), "the environment of a process cannot be read here");
      assertEquals(commandLine, withEnvironment, "the runner has an environment");
      for (var secret :
          List.of(
              "DATABASE_", "jdbc:", database.name(), database.username(), database.password())) {
        assertFalse(withEnvironment.contains(secret), secret);
      }
    }
    runner.onExit().orTimeout(30, TimeUnit.SECONDS).join();
  }

  @Test
  void playsMatchesInARunnerOfTheirOwnWithoutDatabaseSettings()
      throws IOException, InterruptedException {
    var database = TestDatabase.create();
    List<ProcessHandle> both;
    try (var api = TestApi.start(database)) {
      api.validate("export function decide() { return { bids: [] }; }");
      var validationRunner = runner();
      var greedy = greedyVersion(api);

      var started =
          api.post(
              "/api/matches",
              "{\"strategyVersionIds\":[\""
                  + greedy
                  + "\",\""
                  + greedy
                  + "\"],\"seed\":1,\"thinkingFee\":{\"credits\":0,\"instructions\":1}}");
      assertEquals(201, started.statusCode(), started.body());
      var deadline = Instant.now().plus(Duration.ofSeconds(30));
      while (runners().size() < 2) {
        assertTrue(Instant.now().isBefore(deadline), "the match got no runner of its own");
        Thread.onSpinWait();
      }

      both = runners();
      assertTrue(both.contains(validationRunner));
      for (var runner : both) {
        assertEquals(
            processStatus("ww", runner.pid()),
            processStatus("eww", runner.pid()),
            "a runner has an environment");
      }
    }
    for (var runner : both) {
      runner.onExit().orTimeout(30, TimeUnit.SECONDS).join();
    }
  }

  private static String greedyVersion(TestApi api) {
    return api.objects(api.get("/api/strategies")).stream()
        .filter(strategy -> strategy.get("name").equals("Greedy"))
        .map(strategy -> (String) strategy.get("versionId"))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void givesTheRunnerNoDatabaseDriverAndNoFramework() throws IOException {
    var libraries = Path.of(System.getProperty("botRunner.lib"));
    List<String> entries = new ArrayList<>();
    try (var jars = Files.newDirectoryStream(libraries, "*.jar")) {
      for (Path jar : jars) {
        try (var content = new JarFile(jar.toFile())) {
          content.stream().forEach(entry -> entries.add(entry.getName()));
        }
      }
    }

    assertTrue(entries.contains(RUNNER_CLASS.replace('.', '/') + ".class"));
    assertEquals(
        List.of(),
        entries.stream()
            .filter(entry ->
                entry.equals("META-INF/services/java.sql.Driver")
                    || entry.startsWith("io/micronaut/")
                    || entry.startsWith("org/postgresql/"))
            .toList());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "org.graalvm.polyglot.Context",
        "com.oracle.truffle.js.lang.JavaScriptLanguage",
        RUNNER_CLASS
      })
  void keepsTheScriptEngineAndTheRunnerOffTheClassPathOfTheApi(String type) {
    assertThrows(ClassNotFoundException.class, () -> Class.forName(type));
  }

  private static ProcessHandle runner() throws IOException, InterruptedException {
    var runners = runners();
    assertEquals(1, runners.size(), "one runner");
    return runners.getFirst();
  }

  private static List<ProcessHandle> runners() throws IOException, InterruptedException {
    var runners = new ArrayList<ProcessHandle>();
    for (var child : ProcessHandle.current().children().toList()) {
      if (processStatus("ww", child.pid()).contains(RUNNER_CLASS)) {
        runners.add(child);
      }
    }
    return runners;
  }

  private static String processStatus(String options, long pid)
      throws IOException, InterruptedException {
    var ps = new ProcessBuilder("ps", options, "-o", "command=", "-p", Long.toString(pid)).start();
    var output = new String(ps.getInputStream().readAllBytes(), UTF_8).strip();
    assertEquals(0, ps.waitFor());
    return output;
  }
}
