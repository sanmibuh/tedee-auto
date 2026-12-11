package org.sanmibuh.framework.bot.telegram;

import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.context.SmartLifecycle;

public final class TelegramLifecycleNotifier implements SmartLifecycle {

  public TelegramLifecycleNotifier(
      final TelegramMessageDispatcher dispatcher, final LocalizedMessages messages) {
    // No-op
  }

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
