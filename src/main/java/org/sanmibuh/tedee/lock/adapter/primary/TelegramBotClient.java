package org.sanmibuh.tedee.lock.adapter.primary;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.function.Supplier;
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
    final var response =
        execute(
            () ->
                client
                    .get()
                    .uri(
                        uriBuilder ->
                            uriBuilder.path("/getUpdates").queryParam("offset", offset).build())
                    .retrieve()
                    .body(UpdatesResponse.class));
    return response != null && response.result() != null ? response.result() : List.of();
  }

  @Override
  public void sendMessage(final String text) {
    postMessage(new SendMessageRequest(properties.adminChatId(), text, null));
  }

  @Override
  public void sendMessage(final String text, final List<List<InlineButton>> inlineKeyboard) {
    postMessage(
        new SendMessageRequest(
            properties.adminChatId(), text, new InlineKeyboardMarkup(inlineKeyboard)));
  }

  @Override
  public void answerCallbackQuery(final String callbackQueryId) {
    execute(
        () ->
            client
                .post()
                .uri("/answerCallbackQuery")
                .body(new AnswerCallbackQueryRequest(callbackQueryId))
                .retrieve()
                .toBodilessEntity());
  }

  private void postMessage(final SendMessageRequest request) {
    execute(() -> client.post().uri("/sendMessage").body(request).retrieve().toBodilessEntity());
  }

  private <T> @Nullable T execute(final Supplier<@Nullable T> action) {
    try {
      return action.get();
    } catch (final RestClientResponseException exception) {
      if (exception.getStatusCode().is5xxServerError()
          || exception.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) {
        throw new TelegramTemporarilyUnavailableException();
      }
      throw new TelegramNotificationFailedException();
    } catch (final RestClientException _) {
      throw new TelegramTemporarilyUnavailableException();
    }
  }

  record UpdatesResponse(@Nullable List<Update> result) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  record SendMessageRequest(
      @JsonProperty("chat_id") String chatId,
      String text,
      @Nullable @JsonProperty("reply_markup") InlineKeyboardMarkup replyMarkup) {}

  record InlineKeyboardMarkup(
      @JsonProperty("inline_keyboard") List<List<InlineButton>> inlineKeyboard) {}

  record AnswerCallbackQueryRequest(@JsonProperty("callback_query_id") String callbackQueryId) {}
}
