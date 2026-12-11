package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.resilience.RetryProperties;
import org.springframework.boot.logging.LogLevel;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.client.RestClient;

class TelegramBotConfigurationTest {

  private static final TelegramProperties TELEGRAM_PROPERTIES =
      new TelegramProperties(
          "http://telegram.local",
          "bot-token",
          "chat-id",
          "admin-chat-id",
          new RetryProperties(2, 500, 2.0, 5000));

  private final TelegramBotConfiguration sut = new TelegramBotConfiguration();

  @Test
  void should_createTelegramMessageDispatcher_whenConfigured() {
    final var dispatcher = sut.telegramMessageDispatcher(mock(TelegramGateway.class));

    then(dispatcher).isNotNull();
  }

  @Test
  void should_createDeviceDisconnectionAlertManager_whenConfigured() {
    final var alertManager =
        sut.deviceDisconnectionAlertManager(
            mock(TaskScheduler.class),
            Clock.systemUTC(),
            new DisconnectionProperties(Duration.ofMinutes(5)),
            new TelegramMessageDispatcher(mock(TelegramGateway.class)));

    then(alertManager).isNotNull();
  }

  @Test
  void should_createTelegramGateway_whenConfigured() {
    final var gateway = sut.telegramGateway(RestClient.builder(), TELEGRAM_PROPERTIES);

    then(gateway).isInstanceOf(TelegramClient.class);
  }

  @Test
  void should_createTelegramBot_whenConfigured() {
    final var gateway = mock(TelegramGateway.class);
    final var bot =
        sut.telegramBot(
            gateway,
            new TelegramMessageDispatcher(gateway),
            TELEGRAM_PROPERTIES,
            mock(CommandBus.class),
            localizedMessages(Locale.ENGLISH),
            List.of(),
            List.of());

    then(bot).isNotNull();
  }

  @Test
  void should_createTelegramBotPoller_whenConfigured() {
    final var gateway = mock(TelegramGateway.class);
    final var bot =
        new TelegramBot(
            gateway,
            new TelegramMessageDispatcher(gateway),
            TELEGRAM_PROPERTIES,
            mock(CommandBus.class),
            localizedMessages(Locale.ENGLISH),
            List.of(),
            List.of());

    final var poller = sut.telegramBotPoller(gateway, bot);

    then(poller).isNotNull();
  }

  @Test
  void should_createTelegramLogAppender_whenConfigured() {
    final var appender =
        sut.telegramLogAppender(
            new TelegramMessageDispatcher(mock(TelegramGateway.class)),
            new TelegramLoggingProperties(LogLevel.WARN, Duration.ofSeconds(60)),
            Clock.systemUTC());

    then(appender).isNotNull();
  }

  @Test
  void should_createTelegramBotCommandRegistrar_whenConfigured() {
    final var registrar = sut.telegramBotCommandRegistrar(mock(TelegramGateway.class), List.of());

    then(registrar).isNotNull();
  }

  @Test
  void should_createTelegramHealthIndicator_whenConfigured() {
    final var indicator = sut.telegramHealthIndicator(mock(TelegramGateway.class));

    then(indicator).isNotNull();
  }

  @Test
  void should_createTelegramLifecycleNotifier_whenConfigured() {
    final var notifier =
        sut.telegramLifecycleNotifier(
            new TelegramMessageDispatcher(mock(TelegramGateway.class)),
            localizedMessages(Locale.ENGLISH));

    then(notifier).isNotNull();
  }
}
