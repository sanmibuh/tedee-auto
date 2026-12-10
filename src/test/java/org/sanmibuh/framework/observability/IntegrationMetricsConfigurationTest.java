package org.sanmibuh.framework.observability;

import io.micrometer.core.instrument.MeterRegistry;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@ExtendWith(SoftAssertionsExtension.class)
class IntegrationMetricsConfigurationTest {

  private final ApplicationContextRunner sut =
      new ApplicationContextRunner()
          .withUserConfiguration(IntegrationMetricsConfiguration.class, TestConfiguration.class);

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_recordAttemptAndSuccess_whenMonitoredOperationSucceeds() {
    sut.run(context -> {
      final var result = context.getBean(StubGateway.class).call();
      final var registry = context.getBean(MeterRegistry.class);

      softly.then(result).isEqualTo("ok");
      softly.then(count(registry, IntegrationMetricsInterceptor.ATTEMPTS_METRIC)).isEqualTo(1.0);
      softly.then(count(registry, IntegrationMetricsInterceptor.RETRIES_METRIC)).isEqualTo(0.0);
      softly.then(count(registry, IntegrationMetricsInterceptor.SUCCESS_METRIC)).isEqualTo(1.0);
      softly
          .then(count(registry, IntegrationMetricsInterceptor.TRANSIENT_FAILURES_METRIC))
          .isEqualTo(0.0);
      softly
          .then(count(registry, IntegrationMetricsInterceptor.PERMANENT_FAILURES_METRIC))
          .isEqualTo(0.0);
    });
  }

  private double count(final MeterRegistry registry, final String metricName) {
    return registry
        .get(metricName)
        .tag(IntegrationMetricsInterceptor.INTEGRATION_TAG, "tedee")
        .tag(IntegrationMetricsInterceptor.OPERATION_TAG, "lock")
        .counter()
        .count();
  }

  interface StubGateway {

    @MonitoredIntegration(integration = "tedee", operation = "lock")
    String call();
  }

  @Configuration
  static class TestConfiguration {

    @Bean
    StubGateway stubGateway() {
      return () -> "ok";
    }
  }
}
