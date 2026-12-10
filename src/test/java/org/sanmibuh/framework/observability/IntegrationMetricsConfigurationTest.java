package org.sanmibuh.framework.observability;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.resilience.annotation.Retryable;

@ExtendWith(SoftAssertionsExtension.class)
class IntegrationMetricsConfigurationTest {

  private final ApplicationContextRunner sut =
      new ApplicationContextRunner()
          .withUserConfiguration(IntegrationMetricsConfiguration.class, TestConfiguration.class);

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_recordAttemptAndSuccess_whenMonitoredOperationSucceeds() {
    sut.withBean(StubGateway.class, () -> () -> "ok")
        .run(context -> {
          final var result = context.getBean(StubGateway.class).call();
          final var registry = context.getBean(MeterRegistry.class);

          softly.then(result).isEqualTo("ok");
          assertCounters(registry, 1.0, 0.0, 1.0, 0.0, 0.0);
        });
  }

  @Test
  void should_recordPermanentFailureWithoutRetry_whenMonitoredOperationFailsPermanently() {
    sut.withBean(
            StubGateway.class,
            () ->
                () -> {
                  throw new StubPermanentIntegrationException();
                })
        .run(context -> {
          final var gateway = context.getBean(StubGateway.class);
          final var registry = context.getBean(MeterRegistry.class);

          thenThrownBy(gateway::call).isInstanceOf(StubPermanentIntegrationException.class);
          assertCounters(registry, 1.0, 0.0, 0.0, 0.0, 1.0);
        });
  }

  @Test
  void should_recordAttemptRetryTransientFailureAndSuccess_whenOperationRecoversOnRetry() {
    final var attempts = new AtomicInteger();
    final Supplier<String> action =
        () -> {
          if (attempts.incrementAndGet() == 1) {
            throw new StubTransientIntegrationException();
          }
          return "recovered";
        };
    sut.withBean(StubGateway.class, () -> action::get)
        .run(context -> {
          final var result = context.getBean(StubGateway.class).call();
          final var registry = context.getBean(MeterRegistry.class);

          softly.then(result).isEqualTo("recovered");
          assertCounters(registry, 2.0, 1.0, 1.0, 1.0, 0.0);
        });
  }

  @Test
  void should_recordAllAttemptsRetriesAndTransientFailures_whenRetriesAreExhausted() {
    sut.withBean(
            StubGateway.class,
            () ->
                () -> {
                  throw new StubTransientIntegrationException();
                })
        .run(context -> {
          final var gateway = context.getBean(StubGateway.class);
          final var registry = context.getBean(MeterRegistry.class);

          thenThrownBy(gateway::call).isInstanceOf(StubTransientIntegrationException.class);
          assertCounters(registry, 3.0, 2.0, 0.0, 3.0, 0.0);
        });
  }

  private void assertCounters(
      final MeterRegistry registry,
      final double attempts,
      final double retries,
      final double success,
      final double transientFailures,
      final double permanentFailures) {
    softly.then(count(registry, IntegrationMetricsInterceptor.ATTEMPTS_METRIC)).isEqualTo(attempts);
    softly.then(count(registry, IntegrationMetricsInterceptor.RETRIES_METRIC)).isEqualTo(retries);
    softly.then(count(registry, IntegrationMetricsInterceptor.SUCCESS_METRIC)).isEqualTo(success);
    softly
        .then(count(registry, IntegrationMetricsInterceptor.TRANSIENT_FAILURES_METRIC))
        .isEqualTo(transientFailures);
    softly
        .then(count(registry, IntegrationMetricsInterceptor.PERMANENT_FAILURES_METRIC))
        .isEqualTo(permanentFailures);
  }

  private double count(final MeterRegistry registry, final String metricName) {
    return registry
        .get(metricName)
        .tag(IntegrationMetricsInterceptor.INTEGRATION_TAG, "tedee")
        .tag(IntegrationMetricsInterceptor.OPERATION_TAG, "lock")
        .counter()
        .count();
  }

  @Retryable(
      includes = TransientIntegrationException.class,
      maxRetries = 2,
      delay = 1,
      maxDelay = 1)
  interface StubGateway {

    @MonitoredIntegration(integration = "tedee", operation = "lock")
    String call();
  }

  @Configuration
  @EnableResilientMethods
  static class TestConfiguration {}

  private static final class StubPermanentIntegrationException extends IntegrationException {

    private StubPermanentIntegrationException() {
      super("Permanent integration failure");
    }
  }

  private static final class StubTransientIntegrationException
      extends TransientIntegrationException {

    private StubTransientIntegrationException() {
      super("Transient integration failure");
    }
  }
}
