package org.sanmibuh.framework.bot.telegram;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.observability.MonitoredIntegration;
import org.springframework.resilience.annotation.Retryable;

@Retryable(
    includes = TransientIntegrationException.class,
    maxRetriesString = "${sanmibuh.telegram.retry.max-retries}",
    delayString = "${sanmibuh.telegram.retry.initial-interval}",
    multiplierString = "${sanmibuh.telegram.retry.multiplier}",
    maxDelayString = "${sanmibuh.telegram.retry.max-interval}")
@MonitoredIntegration(TelegramProperties.INTEGRATION)
public interface TelegramBotGateway {

  TelegramUpdates getUpdates(long offset);

  void notify(String message);

  void sendMessage(String text);

  void sendMessage(String text, List<List<InlineButton>> inlineKeyboard);

  void answerCallbackQuery(String callbackQueryId);

  void setMyCommands(List<BotCommand> commands);

  BotProfile getMe();

  record BotProfile(long id, @Nullable String username) {}

  record BotCommand(String command, String description) {}

  record InlineButton(String text, @JsonProperty("callback_data") String callbackData) {}

  record TelegramUpdates(long nextOffset, List<TelegramUpdate> updates) {}

  sealed interface TelegramUpdate {

    long updateId();

    long chatId();

    record TextUpdate(long updateId, long chatId, String text) implements TelegramUpdate {}

    record CallbackUpdate(long updateId, long chatId, String callbackQueryId, String data)
        implements TelegramUpdate {}
  }
}
