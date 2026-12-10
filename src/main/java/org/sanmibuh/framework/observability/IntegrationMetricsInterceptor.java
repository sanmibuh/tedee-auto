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
    final var counters = countersFor(invocation.getMethod());
    final var proxyInvocation = (ProxyMethodInvocation) invocation;
    if (proxyInvocation.getUserAttribute(ATTEMPTED_ATTRIBUTE) != null) {
      counters.retries().increment();
    } else {
      proxyInvocation.setUserAttribute(ATTEMPTED_ATTRIBUTE, true);
    }
    counters.attempts().increment();
    try {
      final var result = invocation.proceed();
      counters.success().increment();
      return result;
    } catch (final TransientIntegrationException exception) {
      counters.transientFailures().increment();
      throw exception;
    } catch (final Throwable exception) {
      counters.permanentFailures().increment();
      throw exception;
    }
  }

  private OperationCounters countersFor(final Method method) {
    final var monitored =
        Objects.requireNonNull(
            AnnotatedElementUtils.findMergedAnnotation(method, MonitoredIntegration.class));
    final var tags =
        Tags.of(
            INTEGRATION_TAG, monitored.integration(),
            OPERATION_TAG, monitored.operation());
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
      Counter permanentFailures) {}
}
