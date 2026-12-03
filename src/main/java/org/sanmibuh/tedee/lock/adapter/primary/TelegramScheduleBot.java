package org.sanmibuh.tedee.lock.adapter.primary;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.tedee.ApplicationLocale;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Update;
import org.springframework.context.MessageSource;

@RequiredArgsConstructor
final class TelegramScheduleBot {

  private final TelegramBotGateway gateway;
  private final TelegramProperties properties;
  private final QueryBus queryBus;
  private final MessageSource messages;
  private final ApplicationLocale applicationLocale;

  void handle(final Update update) {
    // No-op
  }
}
