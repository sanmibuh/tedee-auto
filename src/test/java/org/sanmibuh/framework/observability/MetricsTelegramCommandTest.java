package org.sanmibuh.framework.observability;

import static org.assertj.core.api.BDDAssertions.then;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Locale;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;

class MetricsTelegramCommandTest {

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final MetricsTelegramCommand sut =
      new MetricsTelegramCommand(registry, localizedMessages(Locale.ENGLISH));

  @Nested
  class Metadata {

    @Test
    void should_returnMetricsCommandName_whenConfigured() {
      then(sut.command()).isEqualTo("metrics");
    }

    @Test
    void should_returnLocalizedDescription_whenConfigured() {
      then(sut.description()).isEqualTo("Inspect integration reliability metrics");
    }
  }

  @Nested
  class ExecutingCommand {

    @Test
    void should_returnEmptySummary_whenNoIntegrationCallsAreRecorded() {
      then(sut.onCommand()).isEqualTo(new Reply("No integration calls have been recorded yet."));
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
                  📊 Integration metrics:

                  🔹 tedee / getLock
                  📥 Attempts: 2 · ✅ Successes: 2
                  🔄 Retries: 0
                  ⚠️ Transient failures: 0 · ❌ Permanent failures: 0\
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
                  📊 Integration metrics:

                  🔹 telegram / sendMessage
                  📥 Attempts: 10 · ✅ Successes: 3
                  🔄 Retries: 4
                  ⚠️ Transient failures: 2 · ❌ Permanent failures: 5\
                  """));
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
                  📊 Integration metrics:

                  🔹 tedee / get
                  📥 Attempts: 1 · ✅ Successes: 0
                  🔄 Retries: 0
                  ⚠️ Transient failures: 0 · ❌ Permanent failures: 0\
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
                  📊 Integration metrics:

                  🔹 telegram / sendMessage
                  📥 Attempts: 0 · ✅ Successes: 0
                  🔄 Retries: 0
                  ⚠️ Transient failures: 0 · ❌ Permanent failures: 0\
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
                  📊 Integration metrics:

                  🔹 tedee / get
                  📥 Attempts: 1 · ✅ Successes: 0
                  🔄 Retries: 0
                  ⚠️ Transient failures: 0 · ❌ Permanent failures: 0

                  🔹 tedee / lock
                  📥 Attempts: 2 · ✅ Successes: 0
                  🔄 Retries: 0
                  ⚠️ Transient failures: 0 · ❌ Permanent failures: 0

                  🔹 telegram / answerCallbackQuery
                  📥 Attempts: 3 · ✅ Successes: 0
                  🔄 Retries: 0
                  ⚠️ Transient failures: 0 · ❌ Permanent failures: 0\
                  """));
    }
  }
}
