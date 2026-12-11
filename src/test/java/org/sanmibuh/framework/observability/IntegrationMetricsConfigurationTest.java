package org.sanmibuh.framework.observability;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.sanmibuh.framework.observability.IntegrationMetricsAssert.thenIntegrationMetrics;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.resilience.annotation.Retryable;

@ExtendWith(SoftAssertionsExtension.class)
class IntegrationMetricsConfigurationTest {

  private static final String STUB_INTEGRATION = "stub";

  private final ApplicationContextRunner sut =
      new ApplicationContextRunner()
          .withUserConfiguration(IntegrationMetricsConfiguration.class, TestConfiguration.class);

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_createMetricsCommand_whenLocalizedMessagesAreAvailable() {
    sut.withBean(LocalizedMessages.class, () -> localizedMessages(Locale.ENGLISH))
        .run(context ->
            then(context.getBean(MetricsTelegramCommand.class).onCommand())
                .isEqualTo(new Reply("No integration calls have been recorded yet.")));
  }

  @Test
  void should_recordAttemptAndSuccess_whenMonitoredOperationSucceeds() {
    sut.withBean(StubGateway.class, () -> () -> "ok")
        .run(context -> {
          final var result = context.getBean(StubGateway.class).call();
          final var registry = context.getBean(MeterRegistry.class);

          then(result).isEqualTo("ok");
          thenIntegrationMetrics(registry, STUB_INTEGRATION, "call")
              .hasAttempts(1)
              .hasRetries(0)
              .hasSuccesses(1)
              .hasTransientFailures(0)
              .hasPermanentFailures(0);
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
          thenIntegrationMetrics(registry, STUB_INTEGRATION, "call")
              .hasAttempts(1)
              .hasRetries(0)
              .hasSuccesses(0)
              .hasTransientFailures(0)
              .hasPermanentFailures(1);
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

          then(result).isEqualTo("recovered");
          thenIntegrationMetrics(registry, STUB_INTEGRATION, "call")
              .hasAttempts(2)
              .hasRetries(1)
              .hasSuccesses(1)
              .hasTransientFailures(1)
              .hasPermanentFailures(0);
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
          thenIntegrationMetrics(registry, STUB_INTEGRATION, "call")
              .hasAttempts(3)
              .hasRetries(2)
              .hasSuccesses(0)
              .hasTransientFailures(3)
              .hasPermanentFailures(0);
        });
  }

  @Test
  void should_delegateWithoutRecordingMetrics_whenObjectMethodIsInvokedOnProxy() {
    sut.withBean(StubGateway.class, () -> () -> "ok")
        .run(context -> {
          final var gateway = context.getBean(StubGateway.class);
          final var registry = context.getBean(MeterRegistry.class);

          softly.then(gateway.toString()).isNotBlank();
          softly.then(registry.getMeters()).isEmpty();
        });
  }

  @Retryable(
      includes = TransientIntegrationException.class,
      maxRetries = 2,
      delay = 1,
      maxDelay = 1)
  @MonitoredIntegration(STUB_INTEGRATION)
  interface StubGateway {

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
