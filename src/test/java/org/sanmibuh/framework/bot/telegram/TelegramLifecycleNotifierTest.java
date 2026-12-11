package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import nl.altindag.log.LogCaptor;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.domain.IntegrationException;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class TelegramLifecycleNotifierTest {

  @Mock private TelegramBotGateway gateway;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private TelegramLifecycleNotifier sut;

  @BeforeEach
  void setUp() {
    sut = new TelegramLifecycleNotifier(gateway, localizedMessages(Locale.ENGLISH));
  }

  @Nested
  class Starting {

    @Test
    void should_sendStartupMessageAndMarkRunning_whenStarting() {
      sut.start();

      softly.then(sut.isRunning()).isTrue();
      verify(gateway).sendMessage("🟢 Application started");
    }

    @Test
    void should_logWarningWithoutFailingStartup_whenStartupNotificationFails() {
      willThrow(new StubIntegrationException("Telegram down"))
          .given(gateway)
          .sendMessage("🟢 Application started");

      try (final var logCaptor = LogCaptor.forClass(TelegramLifecycleNotifier.class)) {
        sut.start();

        softly.then(sut.isRunning()).isTrue();
        softly
            .then(logCaptor.getWarnLogs())
            .singleElement(STRING)
            .contains("Failed to send Telegram startup notification");
      }
    }
  }

  @Nested
  class Stopping {

    @Test
    void should_sendShutdownMessageAndMarkStopped_whenStopping() {
      sut.start();

      sut.stop();

      softly.then(sut.isRunning()).isFalse();
      verify(gateway).sendMessage("🔴 Application shutting down");
    }

    @Test
    void should_logWarningWithoutFailingShutdown_whenShutdownNotificationFails() {
      sut.start();
      willThrow(new StubIntegrationException("Telegram down"))
          .given(gateway)
          .sendMessage("🔴 Application shutting down");

      try (final var logCaptor = LogCaptor.forClass(TelegramLifecycleNotifier.class)) {
        sut.stop();

        softly.then(sut.isRunning()).isFalse();
        softly
            .then(logCaptor.getWarnLogs())
            .singleElement(STRING)
            .contains("Failed to send Telegram shutdown notification");
      }
    }
  }

  private static final class StubIntegrationException extends IntegrationException {

    private StubIntegrationException(final String message) {
      super(message);
    }
  }
}
