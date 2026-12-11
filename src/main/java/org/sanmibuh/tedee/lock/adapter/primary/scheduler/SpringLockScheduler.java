package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.application.CloseLockCommand;
import org.sanmibuh.tedee.scheduling.TimezoneProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class SpringLockScheduler implements LockScheduler {

  private final TaskScheduler taskScheduler;
  // Breaks the synchronous CommandBus -> EventBus -> LockCronExpressionAddedHandler ->
  // SpringLockScheduler -> CommandBus cycle. ObjectProvider is used instead of @Lazy because
  // Spring AOT instantiates public constructors directly without registering them for reflection,
  // so a @Lazy constructor parameter annotation is not visible at runtime in the native image.
  private final ObjectProvider<CommandBus> commandBus;
  private final TimezoneProperties properties;
  private final Map<ScheduledLockTask, ScheduledFuture<?>> tasks = new ConcurrentHashMap<>();

  @Override
  public void schedule(final int deviceId, final String cronExpression) {
    tasks.computeIfAbsent(
        new ScheduledLockTask(deviceId, cronExpression),
        _ ->
            taskScheduler.schedule(
                () -> commandBus.getObject().dispatch(new CloseLockCommand(deviceId)),
                new CronTrigger(cronExpression, ZoneId.of(properties.timezone()))));
  }

  @Override
  public void cancel(final int deviceId, final String cronExpression) {
    Optional.ofNullable(tasks.remove(new ScheduledLockTask(deviceId, cronExpression)))
        .ifPresent(future -> future.cancel(false));
  }

  private record ScheduledLockTask(int deviceId, String cronExpression) {}
}
