package org.sanmibuh.framework.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.lang.reflect.Method;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.springframework.aop.ProxyMethodInvocation;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;

@RequiredArgsConstructor
final class IntegrationMetricsInterceptor implements MethodInterceptor {

  static final String ATTEMPTS_METRIC = "sanmibuh.integration.attempts";
  static final String RETRIES_METRIC = "sanmibuh.integration.retries";
  static final String SUCCESS_METRIC = "sanmibuh.integration.success";
  static final String TRANSIENT_FAILURES_METRIC = "sanmibuh.integration.failures.transient";
  static final String PERMANENT_FAILURES_METRIC = "sanmibuh.integration.failures.permanent";
  static final String INTEGRATION_TAG = "integration";
  static final String OPERATION_TAG = "operation";

  private static final String ATTEMPTED_ATTRIBUTE =
      IntegrationMetricsInterceptor.class.getName() + ".attempted";

  private final ObjectProvider<MeterRegistry> meterRegistry;

  @Override
  public @Nullable Object invoke(final MethodInvocation invocation) throws Throwable {
    final var method = invocation.getMethod();
    if (method.getDeclaringClass() == Object.class) {
      return invocation.proceed();
    }
    final var counters = countersFor(method);
    counters.recordAttempt((ProxyMethodInvocation) invocation);
    try {
      final var result = invocation.proceed();
      counters.success().increment();
      return result;
    } catch (final Throwable exception) {
      counters.recordFailure(exception);
      throw exception;
    }
  }

  private OperationCounters countersFor(final Method method) {
    final var monitored =
        Objects.requireNonNull(
            AnnotatedElementUtils.findMergedAnnotation(
                method.getDeclaringClass(), MonitoredIntegration.class));
    final var tags =
        Tags.of(
            INTEGRATION_TAG, monitored.value(),
            OPERATION_TAG, method.getName());
    final var registry = meterRegistry.getObject();
    return new OperationCounters(
        registry.counter(ATTEMPTS_METRIC, tags),
        registry.counter(RETRIES_METRIC, tags),
        registry.counter(SUCCESS_METRIC, tags),
        registry.counter(TRANSIENT_FAILURES_METRIC, tags),
        registry.counter(PERMANENT_FAILURES_METRIC, tags));
  }

  private record OperationCounters(
      Counter attempts,
      Counter retries,
      Counter success,
      Counter transientFailures,
      Counter permanentFailures) {

    void recordAttempt(final ProxyMethodInvocation invocation) {
      if (invocation.getUserAttribute(ATTEMPTED_ATTRIBUTE) != null) {
        retries.increment();
      } else {
        invocation.setUserAttribute(ATTEMPTED_ATTRIBUTE, true);
      }
      attempts.increment();
    }

    void recordFailure(final Throwable exception) {
      final var counter =
          exception instanceof TransientIntegrationException
              ? transientFailures
              : permanentFailures;
      counter.increment();
    }
  }
}
