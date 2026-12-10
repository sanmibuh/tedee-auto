package org.sanmibuh.framework.observability;

import static org.assertj.core.api.BDDAssertions.then;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import org.assertj.core.api.AbstractAssert;

public final class IntegrationMetricsAssert
    extends AbstractAssert<IntegrationMetricsAssert, MeterRegistry> {

  private final String integration;
  private final String operation;

  private IntegrationMetricsAssert(
      final MeterRegistry registry, final String integration, final String operation) {
    super(registry, IntegrationMetricsAssert.class);
    this.integration = integration;
    this.operation = operation;
  }

  public static IntegrationMetricsAssert thenIntegrationMetrics(
      final MeterRegistry registry, final String integration, final String operation) {
    return new IntegrationMetricsAssert(registry, integration, operation).hasOnlyBoundedTags();
  }

  public IntegrationMetricsAssert hasAttempts(final double expected) {
    return hasCount(IntegrationMetricsInterceptor.ATTEMPTS_METRIC, expected);
  }

  public IntegrationMetricsAssert hasRetries(final double expected) {
    return hasCount(IntegrationMetricsInterceptor.RETRIES_METRIC, expected);
  }

  public IntegrationMetricsAssert hasSuccesses(final double expected) {
    return hasCount(IntegrationMetricsInterceptor.SUCCESS_METRIC, expected);
  }

  public IntegrationMetricsAssert hasTransientFailures(final double expected) {
    return hasCount(IntegrationMetricsInterceptor.TRANSIENT_FAILURES_METRIC, expected);
  }

  public IntegrationMetricsAssert hasPermanentFailures(final double expected) {
    return hasCount(IntegrationMetricsInterceptor.PERMANENT_FAILURES_METRIC, expected);
  }

  private IntegrationMetricsAssert hasOnlyBoundedTags() {
    final var counter =
        actual
            .get(IntegrationMetricsInterceptor.ATTEMPTS_METRIC)
            .tag(IntegrationMetricsInterceptor.INTEGRATION_TAG, integration)
            .tag(IntegrationMetricsInterceptor.OPERATION_TAG, operation)
            .counter();
    then(counter.getId().getTags())
        .containsExactlyInAnyOrder(
            Tag.of(IntegrationMetricsInterceptor.INTEGRATION_TAG, integration),
            Tag.of(IntegrationMetricsInterceptor.OPERATION_TAG, operation));
    return this;
  }

  private IntegrationMetricsAssert hasCount(final String metricName, final double expected) {
    final var count =
        actual
            .get(metricName)
            .tag(IntegrationMetricsInterceptor.INTEGRATION_TAG, integration)
            .tag(IntegrationMetricsInterceptor.OPERATION_TAG, operation)
            .counter()
            .count();
    then(count).as(metricName).isEqualTo(expected);
    return this;
  }
}
