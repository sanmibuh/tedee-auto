package org.sanmibuh.tedee.lock.adapter.primary;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.springframework.resilience.annotation.Retryable;

@Retryable(
    includes = TransientIntegrationException.class,
    maxRetriesString = "${sanmibuh.notification.telegram.retry.max-retries}",
    delayString = "${sanmibuh.notification.telegram.retry.initial-interval}",
    multiplierString = "${sanmibuh.notification.telegram.retry.multiplier}",
    maxDelayString = "${sanmibuh.notification.telegram.retry.max-interval}")
public interface TelegramBotGateway {

  List<Update> getUpdates(long offset);

  void sendMessage(String text);

  void sendMessage(String text, List<List<InlineButton>> inlineKeyboard);

  void answerCallbackQuery(String callbackQueryId);

  record InlineButton(String text, @JsonProperty("callback_data") String callbackData) {}

  record Update(
      @JsonProperty("update_id") long updateId,
      @Nullable Message message,
      @Nullable @JsonProperty("callback_query") CallbackQuery callbackQuery) {}

  record Message(Chat chat, @Nullable String text) {}

  record CallbackQuery(String id, @Nullable Message message, @Nullable String data) {}

  record Chat(long id) {}
}
