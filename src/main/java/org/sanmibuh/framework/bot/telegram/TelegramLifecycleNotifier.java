package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.context.SmartLifecycle;

@RequiredArgsConstructor
public final class TelegramLifecycleNotifier implements SmartLifecycle {

  private final TelegramBotGateway gateway;
  private final LocalizedMessages messages;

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
