package org.sanmibuh.framework.bot.telegram;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.springframework.scheduling.TaskScheduler;

@RequiredArgsConstructor
public final class DeviceDisconnectionAlertManager {

  private final TaskScheduler taskScheduler;
  private final Clock clock;
  private final DisconnectionProperties properties;
  private final TelegramBotGateway gateway;
  private final Map<AggregateRootId<?>, OutageState> outages = new ConcurrentHashMap<>();

  public void onDisconnected(final AggregateRootId<?> deviceId, final String message) {
    outages.computeIfAbsent(deviceId, key -> scheduleAlert(key, message));
  }

  public void onConnected(final AggregateRootId<?> deviceId, final String message) {
    switch (outages.remove(deviceId)) {
      case OutageState.Pending(final var future) -> future.cancel(false);
      case OutageState.Alerted() -> gateway.sendMessage(message);
      case null -> {
        // No-op
      }
    }
  }

  private OutageState.Pending scheduleAlert(
      final AggregateRootId<?> deviceId, final String message) {
    return new OutageState.Pending(
        taskScheduler.schedule(
            () -> sendAlert(deviceId, message), clock.instant().plus(properties.threshold())));
  }

  private void sendAlert(final AggregateRootId<?> deviceId, final String message) {
    if (outages.computeIfPresent(deviceId, (_, state) -> state.onThresholdElapsed())
        instanceof OutageState.Alerted) {
      gateway.sendMessage(message);
    }
  }

  private sealed interface OutageState {

    default OutageState onThresholdElapsed() {
      return new Alerted();
    }

    record Pending(ScheduledFuture<?> future) implements OutageState {}

    record Alerted() implements OutageState {}
  }
}
