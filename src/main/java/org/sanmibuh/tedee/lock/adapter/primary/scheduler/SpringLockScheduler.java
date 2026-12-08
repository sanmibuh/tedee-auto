package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.tedee.TimezoneProperties;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.application.CloseLockCommand;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class SpringLockScheduler implements LockScheduler {

  private final TaskScheduler taskScheduler;
  private final @Lazy CommandBus commandBus;
  private final TimezoneProperties properties;
  private final Map<ScheduledLockTask, ScheduledFuture<?>> tasks = new ConcurrentHashMap<>();

  @Override
  public void schedule(final int deviceId, final String cronExpression) {
    final var future =
        taskScheduler.schedule(
            () -> commandBus.dispatch(new CloseLockCommand(deviceId)),
            new CronTrigger(cronExpression, ZoneId.of(properties.timezone())));
    Optional.ofNullable(future)
        .ifPresent(
            scheduled -> tasks.put(new ScheduledLockTask(deviceId, cronExpression), scheduled));
  }

  @Override
  public void cancel(final int deviceId, final String cronExpression) {
    Optional.ofNullable(tasks.remove(new ScheduledLockTask(deviceId, cronExpression)))
        .ifPresent(future -> future.cancel(false));
  }

  private record ScheduledLockTask(int deviceId, String cronExpression) {}
}
