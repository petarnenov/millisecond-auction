package io.github.petarnenov.millisecondauction.api.adapter.out.persistence;

import io.github.petarnenov.millisecondauction.api.application.strategy.StoreUnavailableException;
import io.github.petarnenov.millisecondauction.api.application.strategy.UsesStore;
import io.micronaut.aop.InterceptPhase;
import io.micronaut.aop.InterceptorBean;
import io.micronaut.aop.MethodInterceptor;
import io.micronaut.aop.MethodInvocationContext;
import io.micronaut.data.connection.exceptions.ConnectionException;
import jakarta.inject.Singleton;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTransientConnectionException;
import java.util.stream.Stream;

/**
 * Runs outside the transaction of a use case, because a connection can fail to open or be lost
 * while that transaction begins or ends.
 */
@Singleton
@InterceptorBean(UsesStore.class)
final class StoreFailureInterceptor implements MethodInterceptor<Object, Object> {

  private static final String CONNECTION_STATE_CLASS = "08";
  // The server shuts down, restarts or ends the session.
  private static final String SERVER_STOP_STATE_CLASS = "57P";

  @Override
  public int getOrder() {
    return InterceptPhase.TRANSACTION.getPosition() - 1;
  }

  @Override
  public Object intercept(MethodInvocationContext<Object, Object> context) {
    try {
      return context.proceed();
    } catch (RuntimeException failure) {
      if (isConnectionFailure(failure)) {
        throw new StoreUnavailableException(failure);
      }
      throw failure;
    }
  }

  private static boolean isConnectionFailure(Throwable failure) {
    return Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
        .anyMatch(cause -> isAboutConnection(cause) || isLostConnection(cause));
  }

  /**
   * The pool closes a broken connection under the running transaction, so restoring its settings
   * fails and replaces the first error. That failure has no state, while an error of the server or
   * the driver always has one.
   */
  private static boolean isLostConnection(Throwable failure) {
    return failure instanceof ConnectionException
        && failure.getCause() instanceof SQLException sql
        && sql.getSQLState() == null;
  }

  private static boolean isAboutConnection(Throwable failure) {
    return failure instanceof SQLException sql && isConnectionError(sql);
  }

  private static boolean isConnectionError(SQLException failure) {
    if (failure instanceof SQLTransientConnectionException
        || failure instanceof SQLNonTransientConnectionException) {
      return true;
    }
    String state = failure.getSQLState();
    return state != null
        && (state.startsWith(CONNECTION_STATE_CLASS) || state.startsWith(SERVER_STOP_STATE_CLASS));
  }
}
