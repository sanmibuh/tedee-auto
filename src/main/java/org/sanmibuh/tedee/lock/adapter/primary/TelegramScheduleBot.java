package org.sanmibuh.tedee.lock.adapter.primary;

import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.tedee.ApplicationLocale;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Chat;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.InlineButton;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Message;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Update;
import org.sanmibuh.tedee.lock.application.GetAllLocksQuery;
import org.springframework.context.MessageSource;

@Slf4j
@RequiredArgsConstructor
final class TelegramScheduleBot {

  private static final String SCHEDULE_COMMAND = "/schedule";
  private static final String LOCK_CALLBACK_PREFIX = "lock:";

  private final TelegramBotGateway gateway;
  private final TelegramProperties properties;
  private final QueryBus queryBus;
  private final MessageSource messages;
  private final ApplicationLocale applicationLocale;

  void handle(final Update update) {
    final var message = update.message();
    if (message != null) {
      if (isAuthorized(message.chat())) {
        handleMessage(message);
      }
      return;
    }
    final var callbackQuery = update.callbackQuery();
    if (callbackQuery != null && callbackQuery.message() != null) {
      isAuthorized(callbackQuery.message().chat());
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
    if (SCHEDULE_COMMAND.equals(message.text())) {
      handleScheduleCommand();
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

  private String localized(final String code, final Object @Nullable [] args) {
    return messages.getMessage(code, args, applicationLocale.current());
  }
}
