package org.sanmibuh.tedee.notification;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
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
  private final Map<String, ScheduledFuture<?>> pendingAlerts = new ConcurrentHashMap<>();

  public void onDisconnected(final String deviceKey, final String message) {
    pendingAlerts.computeIfAbsent(
        deviceKey,
        _ ->
            taskScheduler.schedule(
                () -> gateway.sendMessage(message), clock.instant().plus(properties.threshold())));
  }

  public void onConnected(final String deviceKey, final String message) {
    Optional.ofNullable(pendingAlerts.remove(deviceKey)).ifPresent(future -> future.cancel(false));
  }
}
