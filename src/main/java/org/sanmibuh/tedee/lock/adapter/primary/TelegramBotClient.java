package org.sanmibuh.tedee.lock.adapter.primary;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.framework.notifier.telegram.TelegramNotificationFailedException;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.notifier.telegram.TelegramTemporarilyUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

final class TelegramBotClient implements TelegramBotGateway {

  private final TelegramProperties properties;
  private final RestClient client;

  TelegramBotClient(final RestClient.Builder builder, final TelegramProperties properties) {
    this.properties = properties;
    client = builder.baseUrl(properties.baseUrl() + "/bot" + properties.botToken()).build();
  }

  @Override
  public List<Update> getUpdates(final long offset) {
    try {
      final var response =
          client
              .get()
              .uri(
                  uriBuilder -> uriBuilder.path("/getUpdates").queryParam("offset", offset).build())
              .retrieve()
              .body(UpdatesResponse.class);
      return Objects.requireNonNull(response).result();
    } catch (final RestClientException exception) {
      throw translateException(exception);
    }
  }

  @Override
  public void sendMessage(final String text) {
    post("/sendMessage", new SendMessageRequest(properties.adminChatId(), text, null));
  }

  @Override
  public void sendMessage(final String text, final List<List<InlineButton>> inlineKeyboard) {
    post(
        "/sendMessage",
        new SendMessageRequest(
            properties.adminChatId(), text, new InlineKeyboardMarkup(inlineKeyboard)));
  }

  @Override
  public void answerCallbackQuery(final String callbackQueryId) {
    post("/answerCallbackQuery", new AnswerCallbackQueryRequest(callbackQueryId));
  }

  private void post(final String path, final Object body) {
    try {
      client.post().uri(path).body(body).retrieve().toBodilessEntity();
    } catch (final RestClientException exception) {
      throw translateException(exception);
    }
  }

  private RuntimeException translateException(final RestClientException exception) {
    if (exception instanceof RestClientResponseException responseException) {
      if (responseException.getStatusCode().is5xxServerError()
          || responseException.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) {
        return new TelegramTemporarilyUnavailableException();
      }
      return new TelegramNotificationFailedException();
    }
    return new TelegramTemporarilyUnavailableException();
  }

  record UpdatesResponse(List<Update> result) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  record SendMessageRequest(
      @JsonProperty("chat_id") String chatId,
      String text,
      @Nullable @JsonProperty("reply_markup") InlineKeyboardMarkup replyMarkup) {}

  record InlineKeyboardMarkup(
      @JsonProperty("inline_keyboard") List<List<InlineButton>> inlineKeyboard) {}

  record AnswerCallbackQueryRequest(@JsonProperty("callback_query_id") String callbackQueryId) {}
}
