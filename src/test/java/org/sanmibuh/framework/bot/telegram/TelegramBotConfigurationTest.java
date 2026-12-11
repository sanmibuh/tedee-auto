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
  void should_createDeviceDisconnectionAlertManager_whenConfigured() {
    final var alertManager =
        sut.deviceDisconnectionAlertManager(
            mock(TaskScheduler.class),
            Clock.systemUTC(),
            new DisconnectionProperties(Duration.ofMinutes(5)),
            mock(TelegramBotGateway.class));

    then(alertManager).isNotNull();
  }

  @Test
  void should_createTelegramBotGateway_whenConfigured() {
    final var gateway = sut.telegramBotGateway(RestClient.builder(), TELEGRAM_PROPERTIES);

    then(gateway).isInstanceOf(TelegramBotClient.class);
  }

  @Test
  void should_createTelegramBot_whenConfigured() {
    final var bot =
        sut.telegramBot(
            mock(TelegramBotGateway.class),
            TELEGRAM_PROPERTIES,
            mock(CommandBus.class),
            localizedMessages(Locale.ENGLISH),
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
            mock(TelegramBotGateway.class),
            new TelegramLoggingProperties(LogLevel.WARN, Duration.ofSeconds(60)),
            Clock.systemUTC());

    then(appender).isNotNull();
  }

  @Test
  void should_createTelegramBotCommandRegistrar_whenConfigured() {
    final var registrar =
        sut.telegramBotCommandRegistrar(mock(TelegramBotGateway.class), List.of());

    then(registrar).isNotNull();
  }

  @Test
  void should_createTelegramHealthIndicator_whenConfigured() {
    final var indicator = sut.telegramHealthIndicator(mock(TelegramBotGateway.class));

    then(indicator).isNotNull();
  }

  @Test
  void should_createTelegramLifecycleNotifier_whenConfigured() {
    final var notifier =
        sut.telegramLifecycleNotifier(
            mock(TelegramBotGateway.class), localizedMessages(Locale.ENGLISH));

    then(notifier).isNotNull();
  }
}
