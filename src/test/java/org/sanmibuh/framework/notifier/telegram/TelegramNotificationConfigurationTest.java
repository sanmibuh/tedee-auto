package org.sanmibuh.framework.notifier.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway;

class TelegramNotificationConfigurationTest {

  private final TelegramNotificationConfiguration sut = new TelegramNotificationConfiguration();

  @Test
  void should_createTelegramNotifier_whenConfigured() {
    final var gateway = mock(TelegramBotGateway.class);
    final var notifier = sut.telegramNotifier(gateway);

    notifier.notify("Lock closed");

    then(notifier).isNotNull();
    verify(gateway).notify("Lock closed");
  }
}
