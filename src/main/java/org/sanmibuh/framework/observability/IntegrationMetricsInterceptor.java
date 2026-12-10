package org.sanmibuh.framework.observability;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

@RequiredArgsConstructor
final class IntegrationMetricsInterceptor implements MethodInterceptor {

  static final String ATTEMPTS_METRIC = "sanmibuh.integration.attempts";
  static final String RETRIES_METRIC = "sanmibuh.integration.retries";
  static final String SUCCESS_METRIC = "sanmibuh.integration.success";
  static final String TRANSIENT_FAILURES_METRIC = "sanmibuh.integration.failures.transient";
  static final String PERMANENT_FAILURES_METRIC = "sanmibuh.integration.failures.permanent";
  static final String INTEGRATION_TAG = "integration";
  static final String OPERATION_TAG = "operation";

  @SuppressWarnings("UnusedVariable")
  private final ObjectProvider<MeterRegistry> meterRegistry;

  @Override
  public @Nullable Object invoke(final MethodInvocation invocation) throws Throwable {
    return invocation.proceed();
  }
}
