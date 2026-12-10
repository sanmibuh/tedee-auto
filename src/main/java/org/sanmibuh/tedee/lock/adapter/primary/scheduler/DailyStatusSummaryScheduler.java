package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.framework.notifier.telegram.SummaryProperties;
import org.sanmibuh.tedee.scheduling.TimezoneProperties;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class DailyStatusSummaryScheduler implements SmartInitializingSingleton {

  private final TaskScheduler taskScheduler;
  private final SummaryProperties summaryProperties;
  private final TimezoneProperties timezoneProperties;
  private final QueryBus queryBus;
  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  @SuppressWarnings("FutureReturnValueIgnored")
  public void afterSingletonsInstantiated() {
    if (summaryProperties.cron().isBlank()) {
      return;
    }
    taskScheduler.schedule(
        this::sendSummary,
        new CronTrigger(summaryProperties.cron(), ZoneId.of(timezoneProperties.timezone())));
  }

  private void sendSummary() {
    // No-op
  }
}
