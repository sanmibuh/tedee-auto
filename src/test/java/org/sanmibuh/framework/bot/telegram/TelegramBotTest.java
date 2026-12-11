package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.domain.DomainException;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.AwaitInput;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Execute;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Menu;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.InlineButton;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.TelegramUpdate.CallbackUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.TelegramUpdate.TextUpdate;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.resilience.RetryProperties;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.support.StaticMessageSource;

@ExtendWith(MockitoExtension.class)
class TelegramBotTest {

  private static final long ADMIN_CHAT_ID = 123456L;
  private static final long UNAUTHORIZED_CHAT_ID = 999999L;

  @Mock private TelegramGateway gateway;
  @Mock private CommandBus commandBus;
  @Mock private TelegramWizard wizard;

  private TelegramMessageDispatcher dispatcher;
  private TelegramBot sut;

  @BeforeEach
  void setUp() {
    final var messageSource = new StaticMessageSource();
    messageSource.addMessage("error.invalid", Locale.ENGLISH, "Invalid value: {0}");
    final var properties =
        new TelegramProperties(
            "http://telegram.local",
            "bot-token",
            "-100123",
            String.valueOf(ADMIN_CHAT_ID),
            new RetryProperties(2, 500, 2.0, 5000));
    dispatcher = new TelegramMessageDispatcher(gateway);
    dispatcher.start();
    sut =
        new TelegramBot(
            gateway,
            dispatcher,
            properties,
            commandBus,
            new LocalizedMessages(messageSource, new WebProperties()),
            List.of(wizard),
            List.of(wizard));
  }

  @AfterEach
  void tearDown() {
    dispatcher.stop();
  }

  @Nested
  class Authorization {

    @Test
    void should_ignoreAndWarn_whenMessageComesFromUnauthorizedChat() {
      try (final var logCaptor = LogCaptor.forClass(TelegramBot.class)) {
        sut.handle(new TextUpdate(1L, UNAUTHORIZED_CHAT_ID, "/test"));
        dispatcher.stop();

        verifyNoInteractions(wizard, commandBus, gateway);
        then(logCaptor.getWarnLogs())
            .singleElement(STRING)
            .contains(String.valueOf(UNAUTHORIZED_CHAT_ID));
      }
    }

    @Test
    void should_ignoreAndWarn_whenCallbackComesFromUnauthorizedChat() {
      try (final var logCaptor = LogCaptor.forClass(TelegramBot.class)) {
        sut.handle(new CallbackUpdate(1L, UNAUTHORIZED_CHAT_ID, "cb-1", "step:1"));
        dispatcher.stop();

        verifyNoInteractions(wizard, commandBus, gateway);
        then(logCaptor.getWarnLogs())
            .singleElement(STRING)
            .contains(String.valueOf(UNAUTHORIZED_CHAT_ID));
      }
    }
  }

  @Nested
  class HandlingMessages {

    @Test
    void should_sendReply_whenCommandReturnsReply() {
      given(wizard.command()).willReturn("test");
      given(wizard.onCommand()).willReturn(new Reply("Empty result"));

      sut.handle(new TextUpdate(1L, ADMIN_CHAT_ID, "/test"));
      dispatcher.stop();

      verify(gateway).sendMessage("Empty result");
    }

    @Test
    void should_sendMenu_whenCommandReturnsMenu() {
      final var keyboard = List.of(List.of(new InlineButton("Option 1", "step:1")));
      given(wizard.command()).willReturn("test");
      given(wizard.onCommand()).willReturn(new Menu("Choose:", keyboard));

      sut.handle(new TextUpdate(1L, ADMIN_CHAT_ID, "/test"));
      dispatcher.stop();

      verify(gateway).sendMessage("Choose:", keyboard);
    }

    @Test
    void should_ignoreMessage_whenTextIsUnhandledAndNoInputIsPending() {
      given(wizard.command()).willReturn("test");

      sut.handle(new TextUpdate(1L, ADMIN_CHAT_ID, "hello"));
      dispatcher.stop();

      verifyNoInteractions(commandBus, gateway);
    }
  }

  @Nested
  class HandlingCallbacksAndPendingInput {

    @Test
    void should_answerCallbackAndDispatchCommand_whenWizardReturnsExecute() {
      final var command = new StubCommand("delete");
      given(wizard.onCallback("del:1")).willReturn(Optional.of(new Execute(command, "Deleted.")));

      sut.handle(new CallbackUpdate(2L, ADMIN_CHAT_ID, "cb-1", "del:1"));
      dispatcher.stop();

      verify(gateway).answerCallbackQuery("cb-1");
      verify(commandBus).dispatch(command);
      verify(gateway).sendMessage("Deleted.");
    }

    @Test
    void should_promptForInputAndBuildCommand_whenWizardReturnsAwaitInput() {
      given(wizard.command()).willReturn("test");
      given(wizard.onCallback("add:1"))
          .willReturn(
              Optional.of(new AwaitInput("Enter value:", StubCommand::new, val -> "Added " + val)));

      sut.handle(new CallbackUpdate(2L, ADMIN_CHAT_ID, "cb-2", "add:1"));
      dispatcher.stop();

      verify(gateway).answerCallbackQuery("cb-2");
      verify(gateway).sendMessage("Enter value:");
      clearInvocations(gateway);
      dispatcher.start();

      sut.handle(new TextUpdate(3L, ADMIN_CHAT_ID, " my-value "));
      dispatcher.stop();

      verify(commandBus).dispatch(new StubCommand("my-value"));
      verify(gateway).sendMessage("Added my-value");
      clearInvocations(commandBus, gateway);
      dispatcher.start();

      sut.handle(new TextUpdate(4L, ADMIN_CHAT_ID, "second-value"));
      dispatcher.stop();

      verifyNoInteractions(commandBus, gateway);
    }

    @Test
    void should_sendLocalizedDomainErrorMessage_whenCommandFailsDomainValidation() {
      given(wizard.command()).willReturn("test");
      given(wizard.onCallback("add:1"))
          .willReturn(
              Optional.of(new AwaitInput("Enter value:", StubCommand::new, val -> "Added " + val)));
      willThrow(new StubDomainException("error.invalid", "bad"))
          .given(commandBus)
          .dispatch(new StubCommand("bad"));
      sut.handle(new CallbackUpdate(2L, ADMIN_CHAT_ID, "cb-3", "add:1"));
      dispatcher.stop();
      clearInvocations(gateway);
      dispatcher.start();

      sut.handle(new TextUpdate(3L, ADMIN_CHAT_ID, "bad"));
      dispatcher.stop();

      verify(gateway).sendMessage("Invalid value: bad");
    }

    @Test
    void
        should_acknowledgeCallbackClearPendingInputAndSendLocalizedError_whenCallbackThrowsDomainException() {
      given(wizard.command()).willReturn("test");
      given(wizard.onCallback("add:1"))
          .willReturn(
              Optional.of(new AwaitInput("Enter value:", StubCommand::new, val -> "Added " + val)));
      given(wizard.onCallback("lock:99")).willThrow(new StubDomainException("error.invalid", "99"));
      sut.handle(new CallbackUpdate(2L, ADMIN_CHAT_ID, "cb-3", "add:1"));
      dispatcher.stop();
      clearInvocations(gateway);
      dispatcher.start();

      sut.handle(new CallbackUpdate(3L, ADMIN_CHAT_ID, "cb-99", "lock:99"));
      dispatcher.stop();

      verify(gateway).answerCallbackQuery("cb-99");
      verify(gateway).sendMessage("Invalid value: 99");
      clearInvocations(commandBus, gateway);
      dispatcher.start();

      sut.handle(new TextUpdate(4L, ADMIN_CHAT_ID, "value"));
      dispatcher.stop();

      verifyNoInteractions(commandBus, gateway);
    }

    @Test
    void should_clearPendingInput_whenCommandIsRestarted() {
      given(wizard.command()).willReturn("test");
      given(wizard.onCommand()).willReturn(new Reply("Restarted"));
      given(wizard.onCallback("add:1"))
          .willReturn(
              Optional.of(new AwaitInput("Enter value:", StubCommand::new, val -> "Added " + val)));
      sut.handle(new CallbackUpdate(2L, ADMIN_CHAT_ID, "cb-4", "add:1"));
      sut.handle(new TextUpdate(3L, ADMIN_CHAT_ID, "/test"));
      dispatcher.stop();
      clearInvocations(commandBus, gateway);
      dispatcher.start();

      sut.handle(new TextUpdate(4L, ADMIN_CHAT_ID, "value"));
      dispatcher.stop();

      verifyNoInteractions(commandBus, gateway);
    }

    @Test
    void should_clearPendingInput_whenNavigationCallbackIsHandled() {
      given(wizard.command()).willReturn("test");
      given(wizard.onCallback("add:1"))
          .willReturn(
              Optional.of(new AwaitInput("Enter value:", StubCommand::new, val -> "Added " + val)));
      given(wizard.onCallback("lock:2"))
          .willReturn(
              Optional.of(new Menu("Lock 2", List.of(List.of(new InlineButton("Add", "add:2"))))));
      sut.handle(new CallbackUpdate(2L, ADMIN_CHAT_ID, "cb-4", "add:1"));
      sut.handle(new CallbackUpdate(3L, ADMIN_CHAT_ID, "cb-5", "lock:2"));
      dispatcher.stop();
      clearInvocations(commandBus, gateway);
      dispatcher.start();

      sut.handle(new TextUpdate(4L, ADMIN_CHAT_ID, "value"));
      dispatcher.stop();

      verifyNoInteractions(commandBus, gateway);
    }

    @Test
    void should_ignoreCallback_whenDataIsUnhandled() {
      given(wizard.onCallback("unknown")).willReturn(Optional.empty());

      sut.handle(new CallbackUpdate(2L, ADMIN_CHAT_ID, "cb-6", "unknown"));
      dispatcher.stop();

      verifyNoInteractions(commandBus, gateway);
    }
  }

  private record StubCommand(String value) implements Command {}

  private static final class StubDomainException extends DomainException {

    private StubDomainException(final String message, final Object... args) {
      super(message, args);
    }
  }
}
