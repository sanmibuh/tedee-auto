package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.NotificationTestSupport.SPANISH;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import java.util.stream.Stream;
import nl.altindag.log.LogCaptor;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.domain.IntegrationException;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class TelegramLifecycleNotifierTest {

  @Mock private TelegramBotGateway gateway;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Nested
  class Starting {

    static Stream<Arguments> startupMessages() {
      return Stream.of(
          Arguments.of(Locale.ENGLISH, "🟢 Application started"),
          Arguments.of(SPANISH, "🟢 Aplicación iniciada"));
    }

    @ParameterizedTest
    @MethodSource("startupMessages")
    void should_sendLocalizedStartupMessageAndMarkRunning_whenStarting(
        final Locale locale, final String expectedMessage) {
      final var sut = new TelegramLifecycleNotifier(gateway, localizedMessages(locale));

      sut.start();

      softly.then(sut.isRunning()).isTrue();
      verify(gateway).sendMessage(expectedMessage);
    }

    @Test
    void should_logWarningWithoutFailingStartup_whenStartupNotificationFails() {
      willThrow(new StubIntegrationException("Telegram down"))
          .given(gateway)
          .sendMessage("🟢 Application started");
      final var sut = new TelegramLifecycleNotifier(gateway, localizedMessages(Locale.ENGLISH));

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

  private static final class StubIntegrationException extends IntegrationException {

    private StubIntegrationException(final String message) {
      super(message);
    }
  }
}
