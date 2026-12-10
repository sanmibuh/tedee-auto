package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.framework.notifier.telegram.SummaryProperties;
import org.sanmibuh.tedee.scheduling.TimezoneProperties;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.support.SimpleTriggerContext;

@ExtendWith(MockitoExtension.class)
class DailyStatusSummarySchedulerTest {

  private static final String CRON = "0 0 9 * * *";
  private static final String TIMEZONE = "Europe/Madrid";

  @Mock TaskScheduler taskScheduler;
  @Mock QueryBus queryBus;
  @Mock Notifier notifier;

  @Captor ArgumentCaptor<Runnable> taskCaptor;
  @Captor ArgumentCaptor<Trigger> triggerCaptor;

  @Nested
  class SchedulingSummary {

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void should_skipScheduling_whenCronIsBlank(final String cron) {
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(cron),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(Locale.ENGLISH));

      sut.afterSingletonsInstantiated();

      verifyNoInteractions(taskScheduler);
    }

    @Test
    void should_scheduleSummaryTaskInConfiguredTimezone_whenCronIsConfigured() {
      final var madrid = ZoneId.of(TIMEZONE);
      final var schedulerClock =
          Clock.fixed(
              ZonedDateTime.of(2026, 1, 15, 0, 0, 0, 0, madrid).toInstant(), ZoneId.of("UTC"));
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(CRON),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(Locale.ENGLISH));

      sut.afterSingletonsInstantiated();

      verify(taskScheduler).schedule(taskCaptor.capture(), triggerCaptor.capture());
      then(triggerCaptor.getValue().nextExecution(new SimpleTriggerContext(schedulerClock)))
          .isEqualTo(ZonedDateTime.of(2026, 1, 15, 9, 0, 0, 0, madrid).toInstant());
    }
  }
}
