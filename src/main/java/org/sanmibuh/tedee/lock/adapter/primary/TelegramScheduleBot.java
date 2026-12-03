package org.sanmibuh.tedee.lock.adapter.primary;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.DomainException;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.tedee.ApplicationLocale;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.CallbackQuery;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Chat;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.InlineButton;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Message;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Update;
import org.sanmibuh.tedee.lock.application.AddLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.GetAllLocksQuery;
import org.sanmibuh.tedee.lock.application.GetLockQuery;
import org.sanmibuh.tedee.lock.application.RemoveLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.UpdateLockCronExpressionCommand;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
final class TelegramScheduleBot {

  private static final String SCHEDULE_COMMAND = "/schedule";
  private static final String LOCK_CALLBACK_PREFIX = "lock:";
  private static final String CRON_CALLBACK_PREFIX = "cron:";
  private static final String ADD_CALLBACK_PREFIX = "add:";
  private static final String EDIT_CALLBACK_PREFIX = "edit:";
  private static final String DELETE_CALLBACK_PREFIX = "del:";

  private final TelegramBotGateway gateway;
  private final TelegramProperties properties;
  private final QueryBus queryBus;
  private final CommandBus commandBus;
  private final MessageSource messages;
  private final ApplicationLocale applicationLocale;

  private @Nullable Consumer<String> pendingCronAction;

  void handle(final Update update) {
    final var message = update.message();
    if (message != null) {
      if (isAuthorized(message.chat())) {
        handleMessage(message);
      }
      return;
    }
    final var callbackQuery = update.callbackQuery();
    if (callbackQuery != null
        && callbackQuery.message() != null
        && isAuthorized(callbackQuery.message().chat())) {
      handleCallbackQuery(callbackQuery);
    }
  }

  private boolean isAuthorized(final Chat chat) {
    if (properties.adminChatId().equals(String.valueOf(chat.id()))) {
      return true;
    }
    log.warn("Ignoring Telegram update from unauthorized chat {}", chat.id());
    return false;
  }

  private void handleMessage(final Message message) {
    final var text = message.text();
    if (text == null) {
      return;
    }
    if (SCHEDULE_COMMAND.equals(text)) {
      pendingCronAction = null;
      handleScheduleCommand();
      return;
    }
    final var action = pendingCronAction;
    if (action != null) {
      pendingCronAction = null;
      action.accept(text.trim());
    }
  }

  private void handleScheduleCommand() {
    final var locks = queryBus.dispatch(new GetAllLocksQuery());
    if (locks.isEmpty()) {
      gateway.sendMessage(localized("schedule.locks.empty", null));
      return;
    }
    final var buttons =
        locks.stream()
            .map(lock -> List.of(new InlineButton(lock.name(), LOCK_CALLBACK_PREFIX + lock.id())))
            .toList();
    gateway.sendMessage(localized("schedule.locks.select", null), buttons);
  }

  private void handleCallbackQuery(final CallbackQuery callbackQuery) {
    final var data = callbackQuery.data();
    if (data == null) {
      return;
    }
    if (data.startsWith(LOCK_CALLBACK_PREFIX)) {
      gateway.answerCallbackQuery(callbackQuery.id());
      final var lockId = Integer.parseInt(data.substring(LOCK_CALLBACK_PREFIX.length()));
      handleLockSelection(lockId);
    } else if (data.startsWith(CRON_CALLBACK_PREFIX)) {
      gateway.answerCallbackQuery(callbackQuery.id());
      final var payload = data.substring(CRON_CALLBACK_PREFIX.length());
      handleCronSelection(payload);
    } else if (data.startsWith(DELETE_CALLBACK_PREFIX)) {
      gateway.answerCallbackQuery(callbackQuery.id());
      final var payload = data.substring(DELETE_CALLBACK_PREFIX.length());
      handleDeleteCron(payload);
    } else if (data.startsWith(ADD_CALLBACK_PREFIX)) {
      gateway.answerCallbackQuery(callbackQuery.id());
      final var lockId = Integer.parseInt(data.substring(ADD_CALLBACK_PREFIX.length()));
      pendingCronAction =
          cron ->
              submitCronAction(
                  cron,
                  () -> commandBus.dispatch(new AddLockCronExpressionCommand(lockId, cron)),
                  "schedule.cron.added");
      gateway.sendMessage(localized("schedule.cron.prompt", null));
    } else if (data.startsWith(EDIT_CALLBACK_PREFIX)) {
      gateway.answerCallbackQuery(callbackQuery.id());
      final var payload = data.substring(EDIT_CALLBACK_PREFIX.length());
      final var separatorIndex = payload.indexOf(':');
      final var lockId = Integer.parseInt(payload.substring(0, separatorIndex));
      final var oldCron = payload.substring(separatorIndex + 1);
      pendingCronAction =
          newCron ->
              submitCronAction(
                  newCron,
                  () ->
                      commandBus.dispatch(
                          new UpdateLockCronExpressionCommand(lockId, oldCron, newCron)),
                  "schedule.cron.updated");
      gateway.sendMessage(localized("schedule.cron.prompt", null));
    }
  }

  private void handleLockSelection(final int lockId) {
    final var lock = queryBus.dispatch(new GetLockQuery(lockId));
    final var cronButtons =
        lock.cronExpressions().stream()
            .map(
                cron ->
                    List.of(new InlineButton(cron, CRON_CALLBACK_PREFIX + lock.id() + ":" + cron)));
    final var addButton =
        Stream.of(
            List.of(
                new InlineButton(
                    localized("schedule.action.add", null), ADD_CALLBACK_PREFIX + lock.id())));
    gateway.sendMessage(
        localized("schedule.lock.schedules", new Object[] {lock.name()}),
        Stream.concat(cronButtons, addButton).toList());
  }

  private void handleCronSelection(final String payload) {
    final var separatorIndex = payload.indexOf(':');
    final var cron = payload.substring(separatorIndex + 1);
    gateway.sendMessage(
        localized("schedule.cron.select", new Object[] {cron}),
        List.of(
            List.of(
                new InlineButton(
                    localized("schedule.action.edit", null), EDIT_CALLBACK_PREFIX + payload),
                new InlineButton(
                    localized("schedule.action.delete", null), DELETE_CALLBACK_PREFIX + payload))));
  }

  private void handleDeleteCron(final String payload) {
    final var separatorIndex = payload.indexOf(':');
    final var lockId = Integer.parseInt(payload.substring(0, separatorIndex));
    final var cron = payload.substring(separatorIndex + 1);
    commandBus.dispatch(new RemoveLockCronExpressionCommand(lockId, cron));
    gateway.sendMessage(localized("schedule.cron.deleted", new Object[] {cron}));
  }

  private void submitCronAction(
      final String cron, final Runnable action, final String confirmationCode) {
    try {
      action.run();
      gateway.sendMessage(localized(confirmationCode, new Object[] {cron}));
    } catch (final DomainException _) {
      gateway.sendMessage(localized("schedule.cron.invalid", new Object[] {cron}));
    }
  }

  private String localized(final String code, final Object @Nullable [] args) {
    return messages.getMessage(code, args, applicationLocale.current());
  }
}
