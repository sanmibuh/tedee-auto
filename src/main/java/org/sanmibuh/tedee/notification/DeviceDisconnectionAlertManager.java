package org.sanmibuh.tedee.notification;

import java.time.Clock;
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

  public void onDisconnected(final String deviceKey, final String message) {
    taskScheduler.schedule(
        () -> gateway.sendMessage(message), clock.instant().plus(properties.threshold()));
  }
}
