package org.sanmibuh.tedee.notification;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class DeviceDisconnectionAlertManager {

  private final TaskScheduler taskScheduler;
  private final Clock clock;
  private final DisconnectionProperties properties;
  private final TelegramBotGateway gateway;
  private final Map<String, OutageState> outages = new ConcurrentHashMap<>();

  public void onDisconnected(final String deviceKey, final String message) {
    outages.computeIfAbsent(deviceKey, key -> scheduleAlert(key, message));
  }

  public void onConnected(final String deviceKey, final String message) {
    switch (outages.remove(deviceKey)) {
      case OutageState.Pending(final var future) -> future.cancel(false);
      case OutageState.Alerted() -> gateway.sendMessage(message);
      case null -> {
        // No-op
      }
    }
  }

  private OutageState.Pending scheduleAlert(final String deviceKey, final String message) {
    return new OutageState.Pending(
        taskScheduler.schedule(
            () -> sendAlert(deviceKey, message), clock.instant().plus(properties.threshold())));
  }

  private void sendAlert(final String deviceKey, final String message) {
    if (outages.computeIfPresent(deviceKey, (_, state) -> state.onThresholdElapsed())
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
