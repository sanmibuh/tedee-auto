package org.sanmibuh.framework.notifier.telegram;

import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.framework.observability.MonitoredIntegration;
import org.springframework.resilience.annotation.Retryable;

@MonitoredIntegration(TelegramProperties.INTEGRATION)
interface TelegramGateway extends Notifier {

  @Override
  @Retryable(
      includes = TransientIntegrationException.class,
      maxRetriesString = "${sanmibuh.notification.telegram.retry.max-retries}",
      delayString = "${sanmibuh.notification.telegram.retry.initial-interval}",
      multiplierString = "${sanmibuh.notification.telegram.retry.multiplier}",
      maxDelayString = "${sanmibuh.notification.telegram.retry.max-interval}")
  void notify(String message);
}
