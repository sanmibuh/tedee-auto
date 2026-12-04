package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.MessageSource;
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

  @Test
  void should_createTelegramBot_whenConfigured() {
    final var bot =
        sut.telegramBot(
            mock(TelegramBotGateway.class),
            new TelegramProperties(
                "http://telegram.local", "bot-token", "chat-id", "admin-chat-id"),
            mock(CommandBus.class),
            mock(MessageSource.class),
            new WebProperties(),
            List.of(),
            List.of());

    then(bot).isNotNull();
  }

  @Test
  void should_createTelegramBotPoller_whenConfigured() {
    final var gateway = mock(TelegramBotGateway.class);
    final var bot =
        new TelegramBot(
            gateway,
            new TelegramProperties(
                "http://telegram.local", "bot-token", "chat-id", "admin-chat-id"),
            mock(CommandBus.class),
            mock(MessageSource.class),
            () -> Locale.ENGLISH,
            List.of(),
            List.of());

    final var poller = sut.telegramBotPoller(gateway, bot);

    then(poller).isNotNull();
  }

  @Test
  void should_resolveDefaultAndConfiguredLocales_whenResolvingLocale() {
    final var defaultProperties = new WebProperties();
    final var spanishProperties = new WebProperties();
    spanishProperties.setLocale(Locale.forLanguageTag("es"));

    then(TelegramBotConfiguration.resolveLocale(defaultProperties)).isEqualTo(Locale.ENGLISH);
    then(TelegramBotConfiguration.resolveLocale(spanishProperties))
        .isEqualTo(Locale.forLanguageTag("es"));
  }
}
