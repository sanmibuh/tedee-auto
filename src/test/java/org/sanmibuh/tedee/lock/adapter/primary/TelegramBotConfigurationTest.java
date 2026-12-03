package org.sanmibuh.tedee.lock.adapter.primary;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.springframework.web.client.RestClient;

class TelegramBotConfigurationTest {

  private final TelegramBotConfiguration sut = new TelegramBotConfiguration();

  @Test
  void should_createTelegramBotGateway_whenConfigured() {
    final var gateway =
        sut.telegramBotGateway(
            RestClient.builder(),
            new TelegramProperties(
                "http://telegram.local", "bot-token", "chat-id", "admin-chat-id"));

    then(gateway).isInstanceOf(TelegramBotClient.class);
  }
}
