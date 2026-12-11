package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.DomainException;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.AwaitInput;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CallbackOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Execute;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Menu;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.TelegramUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.TelegramUpdate.CallbackUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.TelegramUpdate.TextUpdate;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;

@Slf4j
@RequiredArgsConstructor
public final class TelegramBot {

  private static final String COMMAND_PREFIX = "/";

  private final TelegramGateway gateway;
  private final TelegramMessageDispatcher dispatcher;
  private final TelegramProperties properties;
  private final CommandBus commandBus;
  private final LocalizedMessages messages;
  private final List<TelegramCommand> commands;
  private final List<TelegramWizard> wizards;

  private @Nullable AwaitInput pendingInput;

  public void handle(final TelegramUpdate update) {
    if (!isAuthorized(update.chatId())) {
      return;
    }
    try {
      switch (update) {
        case TextUpdate message -> handleMessage(message.text());
        case CallbackUpdate callback -> handleCallback(callback);
      }
    } catch (final DomainException exception) {
      dispatcher.sendMessage(messages.get(exception));
    }
  }

  private boolean isAuthorized(final long chatId) {
    if (properties.adminChatId().equals(String.valueOf(chatId))) {
      return true;
    }
    log.warn("Ignoring Telegram update from unauthorized chat {}", chatId);
    return false;
  }

  private void handleMessage(final String text) {
    commands.stream()
        .filter(command -> (COMMAND_PREFIX + command.command()).equals(text))
        .findFirst()
        .ifPresentOrElse(
            command -> {
              clearPendingInput();
              processOutcome(command.onCommand());
            },
            () -> handlePendingInput(text));
  }

  private void handlePendingInput(final String text) {
    final var awaiting = pendingInput;
    if (awaiting != null) {
      clearPendingInput();
      final var trimmed = text.trim();
      executeCommand(
          awaiting.commandBuilder().apply(trimmed), awaiting.confirmationText().apply(trimmed));
    }
  }

  private void handleCallback(final CallbackUpdate callback) {
    final Optional<CallbackOutcome> outcome;
    try {
      outcome =
          wizards.stream()
              .flatMap(wizard -> wizard.onCallback(callback.data()).stream())
              .findFirst();
    } catch (final DomainException exception) {
      acknowledgeCallback(callback);
      throw exception;
    }
    outcome.ifPresent(resolved -> {
      acknowledgeCallback(callback);
      processOutcome(resolved);
    });
  }

  private void acknowledgeCallback(final CallbackUpdate callback) {
    clearPendingInput();
    gateway.answerCallbackQuery(callback.callbackQueryId());
  }

  private void clearPendingInput() {
    pendingInput = null;
  }

  private void processOutcome(final TelegramBotOutcome outcome) {
    switch (outcome) {
      case Reply(final var text) -> dispatcher.sendMessage(text);
      case Menu(final var text, final var keyboard) -> dispatcher.sendMessage(text, keyboard);
      case Execute(final var command, final var confirmationText) ->
          executeCommand(command, confirmationText);
      case AwaitInput awaiting -> {
        pendingInput = awaiting;
        dispatcher.sendMessage(awaiting.promptText());
      }
    }
  }

  private void executeCommand(final Command command, final String confirmationText) {
    commandBus.dispatch(command);
    dispatcher.sendMessage(confirmationText);
  }
}
