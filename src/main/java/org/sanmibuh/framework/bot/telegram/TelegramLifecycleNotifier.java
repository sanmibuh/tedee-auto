package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.context.SmartLifecycle;

@Slf4j
@RequiredArgsConstructor
public final class TelegramLifecycleNotifier implements SmartLifecycle {

  private static final String APPLICATION_STARTED_CODE = "application.started";
  private static final String APPLICATION_STOPPING_CODE = "application.stopping";

  private final TelegramBotGateway gateway;
  private final LocalizedMessages messages;
  private boolean running;

  @Override
  public void start() {
    running = true;
    sendNotification(APPLICATION_STARTED_CODE, "Failed to send Telegram startup notification");
  }

  @Override
  public void stop() {
    running = false;
    sendNotification(APPLICATION_STOPPING_CODE, "Failed to send Telegram shutdown notification");
  }

  private void sendNotification(final String messageCode, final String failureLogMessage) {
    try {
      gateway.sendMessage(messages.get(messageCode));
    } catch (final IntegrationException exception) {
      log.warn(failureLogMessage, exception);
    }
  }

  @Override
  public boolean isRunning() {
    return running;
  }
}
