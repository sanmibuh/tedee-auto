package org.sanmibuh.ddd.adapter.outbox;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.TaskScheduler;

@RequiredArgsConstructor
final class OutboxPoller implements SmartLifecycle {

  private final TaskScheduler scheduler;
  private final OutboxWorker worker;
  private final Duration pollInterval;

  @Override
  public void start() {
    // No-op
  }

  @Override
  public void stop() {
    // No-op
  }

  @Override
  public boolean isRunning() {
    return false;
  }
}
