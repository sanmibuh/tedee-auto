package org.sanmibuh.framework.observability;

import static org.assertj.core.api.BDDAssertions.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.support.StaticMessageSource;

class MetricsTelegramCommandTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private MetricsTelegramCommand sut;

  @BeforeEach
  void setUp() {
    final var messages = new StaticMessageSource();
    messages.addMessage("metrics.command.description", Locale.ENGLISH, "metrics description");
    messages.addMessage("metrics.summary.empty", Locale.ENGLISH, "empty summary");
    messages.addMessage("metrics.summary.header", Locale.ENGLISH, "metrics header");
    messages.addMessage(
        "metrics.summary.operation",
        Locale.ENGLISH,
        "{0} / {1}\nattempts={2}, retries={3}, successes={4}, transient={5}, permanent={6}");
    sut =
        new MetricsTelegramCommand(registry, new LocalizedMessages(messages, new WebProperties()));
  }

  @Nested
  class Metadata {

    @Test
    void should_returnMetricsCommandName_whenConfigured() {
      then(sut.command()).isEqualTo("metrics");
    }

    @Test
    void should_returnLocalizedDescription_whenConfigured() {
      then(sut.description()).isEqualTo("metrics description");
    }
  }

  @Nested
  class ExecutingCommand {

    @Test
    void should_returnEmptySummary_whenNoIntegrationCallsAreRecorded() {
      then(sut.onCommand()).isEqualTo(new Reply("empty summary"));
    }

    @Test
    void should_returnOperationCounters_whenIntegrationCallsSucceed() {
      final var tags = Tags.of("integration", "tedee", "operation", "getLock");
      registry.counter(IntegrationMetricsInterceptor.ATTEMPTS_METRIC, tags).increment(2);
      registry.counter(IntegrationMetricsInterceptor.RETRIES_METRIC, tags);
      registry.counter(IntegrationMetricsInterceptor.SUCCESS_METRIC, tags).increment(2);
      registry.counter(IntegrationMetricsInterceptor.TRANSIENT_FAILURES_METRIC, tags);
      registry.counter(IntegrationMetricsInterceptor.PERMANENT_FAILURES_METRIC, tags);

      then(sut.onCommand())
          .isEqualTo(
              new Reply(
                  """
                  metrics header

                  tedee / getLock
                  attempts=2, retries=0, successes=2, transient=0, permanent=0\
                  """));
    }

    @Test
    void should_returnFailureAndRetryCounters_whenIntegrationCallsFail() {
      final var tags = Tags.of("integration", "telegram", "operation", "sendMessage");
      registry.counter(IntegrationMetricsInterceptor.ATTEMPTS_METRIC, tags).increment(10);
      registry.counter(IntegrationMetricsInterceptor.RETRIES_METRIC, tags).increment(4);
      registry.counter(IntegrationMetricsInterceptor.SUCCESS_METRIC, tags).increment(3);
      registry.counter(IntegrationMetricsInterceptor.TRANSIENT_FAILURES_METRIC, tags).increment(2);
      registry.counter(IntegrationMetricsInterceptor.PERMANENT_FAILURES_METRIC, tags).increment(5);

      then(sut.onCommand())
          .isEqualTo(
              new Reply(
                  """
                  metrics header

                  telegram / sendMessage
                  attempts=10, retries=4, successes=3, transient=2, permanent=5\
                  """));
    }

    @Test
    void should_includeEveryCounter_whenUsingApplicationMessages() {
      sut = new MetricsTelegramCommand(registry, localizedMessages(Locale.ENGLISH));
      final var tags = Tags.of("integration", "tedee", "operation", "getLock");
      registry.counter(IntegrationMetricsInterceptor.ATTEMPTS_METRIC, tags).increment(11);
      registry.counter(IntegrationMetricsInterceptor.RETRIES_METRIC, tags).increment(22);
      registry.counter(IntegrationMetricsInterceptor.SUCCESS_METRIC, tags).increment(33);
      registry.counter(IntegrationMetricsInterceptor.TRANSIENT_FAILURES_METRIC, tags).increment(44);
      registry.counter(IntegrationMetricsInterceptor.PERMANENT_FAILURES_METRIC, tags).increment(55);

      then(((Reply) sut.onCommand()).text())
          .contains("tedee", "getLock", "11", "22", "33", "44", "55");
    }

    @Test
    void should_hideUnrelatedMetricsAndTags_whenRegistryContainsSensitiveData() {
      registry.counter("other.requests", "token", "unrelated-secret").increment();
      final var tags =
          Tags.of("integration", "tedee", "operation", "get", "token", "integration-secret");
      registry.counter(IntegrationMetricsInterceptor.ATTEMPTS_METRIC, tags).increment();

      then(sut.onCommand())
          .isEqualTo(
              new Reply(
                  """
                  metrics header

                  tedee / get
                  attempts=1, retries=0, successes=0, transient=0, permanent=0\
                  """));
    }

    @Test
    void should_returnZeroForMissingCounters_whenOperationMetricsAreBeingRegistered() {
      final var tags = Tags.of("integration", "telegram", "operation", "sendMessage");
      registry.counter(IntegrationMetricsInterceptor.ATTEMPTS_METRIC, tags);

      then(sut.onCommand())
          .isEqualTo(
              new Reply(
                  """
                  metrics header

                  telegram / sendMessage
                  attempts=0, retries=0, successes=0, transient=0, permanent=0\
                  """));
    }

    @Test
    void should_orderOperationsByIntegrationAndName_whenMultipleOperationsAreRecorded() {
      registry
          .counter(
              IntegrationMetricsInterceptor.ATTEMPTS_METRIC,
              Tags.of("integration", "telegram", "operation", "answerCallbackQuery"))
          .increment(3);
      registry
          .counter(
              IntegrationMetricsInterceptor.ATTEMPTS_METRIC,
              Tags.of("integration", "tedee", "operation", "lock"))
          .increment(2);
      registry
          .counter(
              IntegrationMetricsInterceptor.ATTEMPTS_METRIC,
              Tags.of("integration", "tedee", "operation", "get"))
          .increment();

      then(sut.onCommand())
          .isEqualTo(
              new Reply(
                  """
                  metrics header

                  tedee / get
                  attempts=1, retries=0, successes=0, transient=0, permanent=0

                  tedee / lock
                  attempts=2, retries=0, successes=0, transient=0, permanent=0

                  telegram / answerCallbackQuery
                  attempts=3, retries=0, successes=0, transient=0, permanent=0\
                  """));
    }
  }
}
