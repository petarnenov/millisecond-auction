package io.github.petarnenov.millisecondauction.api.adapter.out.persistence;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** An empty database of its own on the one PostgreSQL server of the test JVM. */
public final class TestDatabase {

  private static final String USERNAME = "mab_api_user";
  private static final String PASSWORD = "pw-" + UUID.randomUUID();
  private static PostgreSQLContainer server;

  private final String name;

  private TestDatabase(String name) {
    this.name = name;
  }

  public static TestDatabase create() {
    var database = new TestDatabase("db_" + UUID.randomUUID().toString().replace("-", ""));
    PostgreSQLContainer running = server();
    try (Connection connection =
            DriverManager.getConnection(running.getJdbcUrl(), USERNAME, PASSWORD);
        var statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + database.name);
    } catch (SQLException failure) {
      throw new IllegalStateException("the test database cannot be created", failure);
    }
    return database;
  }

  private static synchronized PostgreSQLContainer server() {
    if (server == null) {
      server =
          new PostgreSQLContainer(DockerImageName.parse("postgres:17.12-alpine3.25"))
              .withUsername(USERNAME)
              .withPassword(PASSWORD);
      server.start();
    }
    return server;
  }

  public String host() {
    return server().getHost();
  }

  public int port() {
    return server().getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT);
  }

  public String name() {
    return name;
  }

  public String username() {
    return USERNAME;
  }

  public String password() {
    return PASSWORD;
  }

  public String url(int port) {
    return "jdbc:postgresql://" + host() + ":" + port + "/" + name;
  }

  /** The settings the API reads from its environment. */
  public Map<String, Object> settings() {
    return Map.of(
        "DATABASE_URL",
        url(port()),
        "DATABASE_USERNAME",
        USERNAME,
        "DATABASE_PASSWORD",
        PASSWORD,
        "BOT_RUNNER_LIB",
        System.getProperty("botRunner.lib"));
  }

  /** A connection with the credentials of the API. */
  public Connection connect() throws SQLException {
    return DriverManager.getConnection(url(port()), USERNAME, PASSWORD);
  }

  public void execute(String sql) throws SQLException {
    try (Connection connection = connect();
        var statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  /** The first column of every row. */
  public List<String> column(String sql, String... parameters) throws SQLException {
    try (Connection connection = connect();
        var statement = connection.prepareStatement(sql)) {
      for (int index = 0; index < parameters.length; index++) {
        statement.setString(index + 1, parameters[index]);
      }
      try (var rows = statement.executeQuery()) {
        List<String> values = new ArrayList<>();
        while (rows.next()) {
          values.add(rows.getString(1));
        }
        return values;
      }
    }
  }
}
