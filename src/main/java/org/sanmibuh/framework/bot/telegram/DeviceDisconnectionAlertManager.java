package org.sanmibuh.framework.bot.telegram;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.springframework.scheduling.TaskScheduler;

public final class DeviceDisconnectionAlertManager {

  private final TaskScheduler taskScheduler;
  private final Clock clock;
  private final DisconnectionProperties properties;
  private final Map<AggregateRootId<?>, OutageState> outages = new ConcurrentHashMap<>();

  public DeviceDisconnectionAlertManager(
      final TaskScheduler taskScheduler,
      final Clock clock,
      final DisconnectionProperties properties,
      final TelegramMessageDispatcher dispatcher) {
    this.taskScheduler = taskScheduler;
    this.clock = clock;
    this.properties = properties;
  }

  public void onDisconnected(final AggregateRootId<?> deviceId, final String message) {
    outages.compute(deviceId, (_, state) -> state != null ? state : scheduleAlert());
  }

  public void onConnected(final AggregateRootId<?> deviceId, final String message) {
    // No-op
  }

  private OutageState.Pending scheduleAlert() {
    final var token = new Object();
    final var future =
        taskScheduler.schedule(() -> {}, clock.instant().plus(properties.threshold()));
    return new OutageState.Pending(token, future);
  }

  private sealed interface OutageState {

    record Pending(Object token, ScheduledFuture<?> future) implements OutageState {}
  }
}
