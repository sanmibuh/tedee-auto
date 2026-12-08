package org.sanmibuh.tedee.lock.adapter.primary;

import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.application.CloseLockCommand;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class SpringLockScheduler implements LockScheduler {

  private final TaskScheduler taskScheduler;
  private final CommandBus commandBus;
  private final TimezoneProperties properties;

  @Override
  public void schedule(final int deviceId, final String cronExpression) {
    final var _ =
        taskScheduler.schedule(
            () -> commandBus.dispatch(new CloseLockCommand(deviceId)),
            new CronTrigger(cronExpression, ZoneId.of(properties.timezone())));
  }

  @Override
  public void cancel(final int deviceId, final String cronExpression) {
    // No-op
  }
}
