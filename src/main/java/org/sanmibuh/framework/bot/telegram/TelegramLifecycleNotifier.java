package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.context.SmartLifecycle;

@RequiredArgsConstructor
public final class TelegramLifecycleNotifier implements SmartLifecycle {

  private static final String APPLICATION_STARTED_CODE = "application.started";

  private final TelegramBotGateway gateway;
  private final LocalizedMessages messages;
  private boolean running;

  @Override
  public void start() {
    running = true;
    gateway.sendMessage(messages.get(APPLICATION_STARTED_CODE));
  }

  @Override
  public void stop() {
    // No-op
  }

  @Override
  public boolean isRunning() {
    return running;
  }
}
