package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate;
import org.springframework.scheduling.annotation.Scheduled;

@Slf4j
@RequiredArgsConstructor
public final class TelegramBotPoller {

  private final TelegramBotGateway gateway;
  private final TelegramBot bot;

  private long offset;

  @Scheduled(
      fixedDelayString = "${sanmibuh.bot.telegram.poll-delay}",
      initialDelayString = "${sanmibuh.bot.telegram.poll-delay}")
  void poll() {
    try {
      final var batch = gateway.getUpdates(offset);
      offset = batch.nextOffset();
      batch.updates().forEach(this::handleUpdate);
    } catch (final IntegrationException exception) {
      log.warn("Failed to poll Telegram updates", exception);
    }
  }

  private void handleUpdate(final TelegramUpdate update) {
    try {
      bot.handle(update);
    } catch (final IntegrationException exception) {
      log.warn("Failed to handle Telegram update {}", update.updateId(), exception);
    }
  }
}
