package org.sanmibuh.tedee.lock.adapter.primary;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
final class TelegramBotPoller {

  private final TelegramBotGateway gateway;
  private final TelegramScheduleBot bot;

  private long offset;

  @Scheduled(
      fixedDelayString = "${sanmibuh.bot.telegram.poll-delay}",
      initialDelayString = "${sanmibuh.bot.telegram.poll-delay}")
  void poll() {
    try {
      for (final var update : gateway.getUpdates(offset)) {
        offset = update.updateId() + 1;
        handleUpdate(update);
      }
    } catch (final IntegrationException exception) {
      log.warn("Failed to poll Telegram updates", exception);
    }
  }

  private void handleUpdate(final Update update) {
    try {
      bot.handle(update);
    } catch (final IntegrationException exception) {
      log.warn("Failed to handle Telegram update {}", update.updateId(), exception);
    }
  }
}
