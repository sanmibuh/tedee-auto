package org.sanmibuh.framework.bot.telegram;

import static org.mockito.Mockito.verify;
import static org.sanmibuh.tedee.NotificationTestSupport.SPANISH;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import java.util.stream.Stream;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class TelegramLifecycleNotifierTest {

  @Mock private TelegramBotGateway gateway;

  @InjectSoftAssertions private BDDSoftAssertions softly;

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
}
