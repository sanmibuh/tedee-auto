package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.InlineButton;
import org.sanmibuh.framework.notifier.Notifier;
import org.springframework.context.SmartLifecycle;

public final class TelegramMessageDispatcher implements Notifier, SmartLifecycle {

  TelegramMessageDispatcher(final TelegramGateway gateway) {
    // No-op
  }

  @Override
  public void notify(final String message) {
    // No-op
  }

  public void sendMessage(final String text) {
    // No-op
  }

  public void sendMessage(final String text, final List<List<InlineButton>> inlineKeyboard) {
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
