package io.github.petarnenov.millisecondauction.api.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.petarnenov.millisecondauction.api.application.strategy.StoreUnavailableException;
import io.micronaut.aop.MethodInvocationContext;
import io.micronaut.data.connection.exceptions.ConnectionException;
import io.micronaut.data.connection.exceptions.NoConnectionException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTransientConnectionException;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class StoreFailureInterceptorTest {

  private final StoreFailureInterceptor interceptor = new StoreFailureInterceptor();

  static Stream<SQLException> connectionFailures() {
    return Stream.of(
        new SQLTransientConnectionException("no connection in time"),
        new SQLNonTransientConnectionException("refused"),
        new SQLException("lost", "08006"),
        new SQLException("unable to connect", "08001"),
        new SQLException("ended by the administrator", "57P01"));
  }

  @ParameterizedTest
  @MethodSource("connectionFailures")
  void reportsAConnectionFailureAsAnUnavailableStore(SQLException cause) {
    var failure = new IllegalStateException(new RuntimeException(cause));

    var reported =
        assertThrows(StoreUnavailableException.class, () -> intercept(throwing(failure)));

    assertSame(failure, reported.getCause());
  }

  static Stream<RuntimeException> lostConnections() {
    var lost = new ConnectionException("cannot restore", new SQLException("Connection is closed"));
    return Stream.of(lost, new IllegalStateException(lost));
  }

  @ParameterizedTest
  @MethodSource("lostConnections")
  void reportsAConnectionThatThePoolClosedAsAnUnavailableStore(RuntimeException failure) {
    var reported =
        assertThrows(StoreUnavailableException.class, () -> intercept(throwing(failure)));

    assertSame(failure, reported.getCause());
  }

  static Stream<RuntimeException> otherFailures() {
    return Stream.of(
        new IllegalStateException(new SQLException("duplicate key", "23505")),
        new IllegalStateException(new SQLException("statement cancelled", "57014")),
        new IllegalStateException(new SQLException("no state")),
        new ConnectionException("refused setting", new SQLException("read only", "25006")),
        new ConnectionException("no cause"),
        new ConnectionException(
            "indirect cause", new IllegalStateException(new SQLException("no state"))),
        new NoConnectionException("no connection is bound"),
        new UncheckedIOException(new IOException("not the store")),
        new IllegalArgumentException("a defect"));
  }

  @ParameterizedTest
  @MethodSource("otherFailures")
  void rethrowsEveryOtherFailureUnchanged(RuntimeException failure) {
    var thrown = assertThrows(RuntimeException.class, () -> intercept(throwing(failure)));

    assertSame(failure, thrown);
  }

  @Test
  void returnsTheResultOfTheUseCase() {
    assertEquals("result", intercept(() -> "result"));
  }

  private static Supplier<Object> throwing(RuntimeException failure) {
    return () -> {
      throw failure;
    };
  }

  @SuppressWarnings("unchecked")
  private Object intercept(Supplier<Object> useCase) {
    var context =
        (MethodInvocationContext<Object, Object>)
            Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {MethodInvocationContext.class},
                (proxy, method, arguments) -> useCase.get());
    return interceptor.intercept(context);
  }
}
