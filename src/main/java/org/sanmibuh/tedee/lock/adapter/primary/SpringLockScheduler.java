package org.sanmibuh.tedee.lock.adapter.primary;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class SpringLockScheduler implements LockScheduler {

  private final TaskScheduler taskScheduler;
  private final CommandBus commandBus;
  private final TimezoneProperties properties;

  @Override
  public void schedule(final int deviceId, final String cronExpression) {
    // No-op
  }
}
