package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.ScheduledFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.tedee.lock.application.CloseLockCommand;
import org.sanmibuh.tedee.scheduling.TimezoneProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.support.SimpleTriggerContext;

@ExtendWith(MockitoExtension.class)
class SpringLockSchedulerTest {

  private static final int DEVICE_ID = 12345;
  private static final String CRON = "0 30 21 * * *";
  private static final String TIMEZONE = "Asia/Tokyo";

  @Mock TaskScheduler taskScheduler;
  @Mock ObjectProvider<CommandBus> commandBusProvider;
  @Mock CommandBus commandBus;
  @Mock ScheduledFuture<?> scheduledFuture;

  @Captor ArgumentCaptor<Runnable> taskCaptor;
  @Captor ArgumentCaptor<Trigger> triggerCaptor;

  SpringLockScheduler sut;

  @BeforeEach
  void setUp() {
    sut =
        new SpringLockScheduler(
            taskScheduler, commandBusProvider, new TimezoneProperties(TIMEZONE));
  }

  @Nested
  class SchedulingLock {

    @Test
    void should_scheduleCloseLockTaskInConfiguredTimezone_whenSchedulingLock() {
      final var tokyo = ZoneId.of(TIMEZONE);
      final var schedulerClock =
          Clock.fixed(
              ZonedDateTime.of(2026, 1, 15, 0, 0, 0, 0, tokyo).toInstant(), ZoneId.of("UTC"));
      given(commandBusProvider.getObject()).willReturn(commandBus);

      sut.schedule(DEVICE_ID, CRON);

      verify(taskScheduler).schedule(taskCaptor.capture(), triggerCaptor.capture());
      taskCaptor.getValue().run();
      verify(commandBus).dispatch(new CloseLockCommand(DEVICE_ID));
      then(triggerCaptor.getValue().nextExecution(new SimpleTriggerContext(schedulerClock)))
          .isEqualTo(ZonedDateTime.of(2026, 1, 15, 21, 30, 0, 0, tokyo).toInstant());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_notScheduleDuplicateTask_whenLockCronExpressionIsAlreadyScheduled() {
      given(taskScheduler.schedule(any(Runnable.class), any(Trigger.class)))
          .willReturn((ScheduledFuture) scheduledFuture);

      sut.schedule(DEVICE_ID, CRON);
      sut.schedule(DEVICE_ID, CRON);

      verify(taskScheduler, times(1)).schedule(any(Runnable.class), any(Trigger.class));
    }
  }

  @Nested
  class CancellingLock {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_cancelScheduledTask_whenCancellingScheduledLock() {
      given(taskScheduler.schedule(any(Runnable.class), any(Trigger.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      sut.schedule(DEVICE_ID, CRON);

      sut.cancel(DEVICE_ID, CRON);

      verify(scheduledFuture).cancel(false);
    }
  }
}
