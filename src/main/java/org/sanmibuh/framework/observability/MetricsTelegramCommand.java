package org.sanmibuh.framework.observability;

import static org.sanmibuh.framework.observability.IntegrationMetricsInterceptor.ATTEMPTS_METRIC;
import static org.sanmibuh.framework.observability.IntegrationMetricsInterceptor.INTEGRATION_TAG;
import static org.sanmibuh.framework.observability.IntegrationMetricsInterceptor.OPERATION_TAG;
import static org.sanmibuh.framework.observability.IntegrationMetricsInterceptor.PERMANENT_FAILURES_METRIC;
import static org.sanmibuh.framework.observability.IntegrationMetricsInterceptor.RETRIES_METRIC;
import static org.sanmibuh.framework.observability.IntegrationMetricsInterceptor.SUCCESS_METRIC;
import static org.sanmibuh.framework.observability.IntegrationMetricsInterceptor.TRANSIENT_FAILURES_METRIC;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Comparator;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramCommand;
import org.sanmibuh.framework.i18n.LocalizedMessages;

@RequiredArgsConstructor
final class MetricsTelegramCommand implements TelegramCommand {

  private final MeterRegistry registry;
  private final LocalizedMessages messages;

  @Override
  public String command() {
    return "metrics";
  }

  @Override
  public String description() {
    return messages.get("metrics.command.description");
  }

  @Override
  public CommandOutcome onCommand() {
    final var attempts = registry.find(ATTEMPTS_METRIC).counters();
    if (attempts.isEmpty()) {
      return new Reply(messages.get("metrics.summary.empty"));
    }
    final var operations =
        attempts.stream()
            .sorted(
                Comparator.comparing((Counter counter) -> tag(counter, INTEGRATION_TAG))
                    .thenComparing(counter -> tag(counter, OPERATION_TAG)))
            .map(this::renderOperation)
            .collect(Collectors.joining("\n\n"));
    return new Reply(messages.get("metrics.summary.header") + "\n\n" + operations);
  }

  private String renderOperation(final Counter attempts) {
    return messages.get(
        "metrics.summary.operation",
        tag(attempts, INTEGRATION_TAG),
        tag(attempts, OPERATION_TAG),
        (long) attempts.count(),
        count(RETRIES_METRIC, attempts),
        count(SUCCESS_METRIC, attempts),
        count(TRANSIENT_FAILURES_METRIC, attempts),
        count(PERMANENT_FAILURES_METRIC, attempts));
  }

  private long count(final String name, final Counter attempts) {
    final var counter = registry.find(name).tags(attempts.getId().getTags()).counter();
    return counter == null ? 0 : (long) counter.count();
  }

  private static String tag(final Counter counter, final String name) {
    return Objects.requireNonNull(counter.getId().getTag(name));
  }
}
