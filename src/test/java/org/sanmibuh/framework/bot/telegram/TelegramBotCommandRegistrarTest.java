package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenCode;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.BotCommand;

@ExtendWith(MockitoExtension.class)
class TelegramBotCommandRegistrarTest {

  @Mock private TelegramBotGateway gateway;
  @Mock private TelegramCommand command;

  @Test
  void should_registerDiscoveredCommands_whenSingletonsAreInstantiated() {
    given(command.command()).willReturn("schedule");
    given(command.description()).willReturn("Manage lock schedules");
    final var sut = new TelegramBotCommandRegistrar(gateway, List.of(command));

    sut.afterSingletonsInstantiated();

    verify(gateway).setMyCommands(List.of(new BotCommand("schedule", "Manage lock schedules")));
  }

  @Test
  void should_skipRegistration_whenNoCommandsAreDiscovered() {
    final var sut = new TelegramBotCommandRegistrar(gateway, List.of());

    sut.afterSingletonsInstantiated();

    verifyNoInteractions(gateway);
  }

  @Test
  void should_logWarningWithoutFailingStartup_whenCommandRegistrationFails() {
    given(command.command()).willReturn("schedule");
    given(command.description()).willReturn("Manage lock schedules");
    final var botCommands = List.of(new BotCommand("schedule", "Manage lock schedules"));
    willThrow(new StubIntegrationException("Telegram down"))
        .given(gateway)
        .setMyCommands(botCommands);
    final var sut = new TelegramBotCommandRegistrar(gateway, List.of(command));

    try (final var logCaptor = LogCaptor.forClass(TelegramBotCommandRegistrar.class)) {
      thenCode(sut::afterSingletonsInstantiated).doesNotThrowAnyException();
      then(logCaptor.getWarnLogs())
          .singleElement(STRING)
          .contains("Failed to register Telegram bot commands");
    }
  }

  private static final class StubIntegrationException extends IntegrationException {

    private StubIntegrationException(final String message) {
      super(message);
    }
  }
}
