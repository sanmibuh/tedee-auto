package org.sanmibuh.ddd.adapter.outbox;

import java.time.Duration;
import java.util.concurrent.ScheduledFuture;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.TaskScheduler;

@RequiredArgsConstructor
final class OutboxPoller implements SmartLifecycle {

  private final TaskScheduler scheduler;
  private final OutboxWorker worker;
  private final Duration pollInterval;

  private @Nullable ScheduledFuture<?> polling;

  @Override
  public synchronized void start() {
    polling = scheduler.scheduleWithFixedDelay(worker::processBatch, pollInterval);
  }

  @Override
  public synchronized void stop() {
    if (polling != null) {
      polling.cancel(false);
      polling = null;
    }
  }

  @Override
  public synchronized boolean isRunning() {
    return polling != null;
  }
}
