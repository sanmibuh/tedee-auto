package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.DomainException;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate.CallbackUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate.TextUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.AwaitInput;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Execute;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Menu;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.springframework.context.MessageSource;

@Slf4j
@RequiredArgsConstructor
public final class TelegramBot {

  private final TelegramBotGateway gateway;
  private final TelegramProperties properties;
  private final CommandBus commandBus;
  private final MessageSource messages;
  private final Supplier<Locale> localeSupplier;
  private final List<TelegramCommand> commands;
  private final List<TelegramWizard> wizards;

  private @Nullable AwaitInput pendingInput;

  public void handle(final TelegramUpdate update) {
    if (!isAuthorized(update.chatId())) {
      return;
    }
    switch (update) {
      case TextUpdate message -> handleMessage(message.text());
      case CallbackUpdate callback -> handleCallback(callback);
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
        .flatMap(command -> command.onCommand(text).stream())
        .findFirst()
        .ifPresentOrElse(
            outcome -> {
              clearPendingInput();
              processOutcome(outcome);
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
    wizards.stream()
        .flatMap(wizard -> wizard.onCallback(callback.data()).stream())
        .findFirst()
        .ifPresent(outcome -> {
          clearPendingInput();
          gateway.answerCallbackQuery(callback.callbackQueryId());
          processOutcome(outcome);
        });
  }

  private void clearPendingInput() {
    pendingInput = null;
  }

  private void processOutcome(final TelegramBotOutcome outcome) {
    switch (outcome) {
      case Reply(final var text) -> gateway.sendMessage(text);
      case Menu(final var text, final var keyboard) -> gateway.sendMessage(text, keyboard);
      case Execute(final var command, final var confirmationText) ->
          executeCommand(command, confirmationText);
      case AwaitInput awaiting -> {
        pendingInput = awaiting;
        gateway.sendMessage(awaiting.promptText());
      }
    }
  }

  private void executeCommand(final Command command, final String confirmationText) {
    try {
      commandBus.dispatch(command);
      gateway.sendMessage(confirmationText);
    } catch (final DomainException exception) {
      gateway.sendMessage(
          messages.getMessage(
              exception.getMessage(), exception.getArgs().toArray(), localeSupplier.get()));
    }
  }
}
