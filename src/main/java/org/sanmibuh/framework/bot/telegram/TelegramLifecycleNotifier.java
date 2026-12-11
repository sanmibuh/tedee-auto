package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.context.SmartLifecycle;

@RequiredArgsConstructor
public final class TelegramLifecycleNotifier implements SmartLifecycle {

  private static final String APPLICATION_STARTED_CODE = "application.started";
  private static final String APPLICATION_STOPPING_CODE = "application.stopping";

  private final TelegramMessageDispatcher dispatcher;
  private final LocalizedMessages messages;
  private boolean running;

  @Override
  public void start() {
    running = true;
    dispatcher.sendMessage(messages.get(APPLICATION_STARTED_CODE));
  }

  @Override
  public void stop() {
    running = false;
    dispatcher.sendMessage(messages.get(APPLICATION_STOPPING_CODE));
  }

  @Override
  public boolean isRunning() {
    return running;
  }
}
