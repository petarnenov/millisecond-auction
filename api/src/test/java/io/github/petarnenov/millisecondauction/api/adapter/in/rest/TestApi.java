package io.github.petarnenov.millisecondauction.api.adapter.in.rest;

import io.github.petarnenov.millisecondauction.api.adapter.out.persistence.TestDatabase;
import io.micronaut.context.ApplicationContext;
import io.micronaut.core.type.Argument;
import io.micronaut.inject.qualifiers.Qualifiers;
import io.micronaut.json.JsonMapper;
import io.micronaut.runtime.server.EmbeddedServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The running API on a free port, and the requests of a client. */
public final class TestApi implements AutoCloseable {

  private static final Duration REQUEST_DEADLINE = Duration.ofSeconds(60);

  private final ApplicationContext context;
  private final HttpClient client = HttpClient.newHttpClient();
  private final URI address;

  private TestApi(ApplicationContext context) {
    this.context = context;
    this.address = context.getBean(EmbeddedServer.class).start().getURI();
  }

  public static TestApi start(TestDatabase database) {
    return start(database.settings());
  }

  /** Reads no variable of the machine, so only the given settings exist. */
  public static TestApi start(Map<String, Object> settings) {
    Map<String, Object> properties = new LinkedHashMap<>(settings);
    properties.put("micronaut.server.port", -1);
    return new TestApi(context(properties));
  }

  // The build passes botRunner.lib to the tests as a system property, which would take the place of
  // the setting under test.
  private static ApplicationContext context(Map<String, Object> properties) {
    String installed = System.clearProperty("botRunner.lib");
    try {
      return ApplicationContext.builder()
          .environmentPropertySource(false)
          .properties(properties)
          .start();
    } finally {
      if (installed != null) {
        System.setProperty("botRunner.lib", installed);
      }
    }
  }

  public <T> T bean(Class<T> type) {
    return context.getBean(type);
  }

  public <T> T bean(Class<T> type, String name) {
    return context.getBean(type, Qualifiers.byName(name));
  }

  public HttpResponse<String> get(String path) {
    return send(request(path).GET());
  }

  public HttpResponse<String> post(String path, String body) {
    return send(
        request(path)
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(body)));
  }

  public HttpResponse<String> send(HttpRequest.Builder request) {
    return send(request, BodyHandlers.ofString());
  }

  private <T> HttpResponse<T> send(
      HttpRequest.Builder request, HttpResponse.BodyHandler<T> handler) {
    try {
      return client.send(request.build(), handler);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("interrupted", interrupted);
    }
  }

  public HttpResponse<byte[]> bytes(HttpRequest.Builder request) {
    return send(request, BodyHandlers.ofByteArray());
  }

  public HttpRequest.Builder request(String path) {
    return HttpRequest.newBuilder(address.resolve(path)).timeout(REQUEST_DEADLINE);
  }

  public HttpResponse<String> save(String name, String code) {
    return post("/api/strategies", json(Map.of("name", name, "code", code)));
  }

  public HttpResponse<String> validate(String code) {
    return post("/api/strategies/validate", json(Map.of("code", code)));
  }

  public String json(Object value) {
    try {
      return context.getBean(JsonMapper.class).writeValueAsString(value);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  public Map<String, Object> object(HttpResponse<String> response) {
    return object(response.body());
  }

  public Map<String, Object> object(String json) {
    return parse(json, Argument.mapOf(String.class, Object.class));
  }

  /** The entries of an array of objects. */
  @SuppressWarnings("unchecked")
  public List<Map<String, Object>> objects(HttpResponse<String> response) {
    return (List<Map<String, Object>>) parse(response.body(), Argument.of(Object.class));
  }

  private <T> T parse(String json, Argument<T> type) {
    try {
      return context.getBean(JsonMapper.class).readValue(json, type);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  @Override
  public void close() {
    client.close();
    context.close();
  }
}
