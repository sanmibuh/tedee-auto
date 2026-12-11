package org.sanmibuh.framework.bot.telegram;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate.CallbackUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate.TextUpdate;
import org.sanmibuh.framework.notifier.telegram.TelegramNotificationFailedException;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.notifier.telegram.TelegramTemporarilyUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

final class TelegramBotClient implements TelegramBotGateway {

  private static final int MAX_MESSAGE_LENGTH = 4096;
  private static final String GET_UPDATES_PATH = "/getUpdates?offset={offset}";
  private static final String SEND_MESSAGE_PATH = "/sendMessage";
  private static final String ANSWER_CALLBACK_QUERY_PATH = "/answerCallbackQuery";
  private static final String SET_MY_COMMANDS_PATH = "/setMyCommands";
  private static final String GET_ME_PATH = "/getMe";

  private final TelegramProperties properties;
  private final RestClient client;

  TelegramBotClient(final RestClient.Builder builder, final TelegramProperties properties) {
    this.properties = properties;
    client =
        builder
            .baseUrl(properties.baseUrl() + "/bot{botToken}")
            .defaultUriVariables(Map.of("botToken", properties.botToken()))
            .build();
  }

  @Override
  public TelegramUpdates getUpdates(final long offset) {
    try {
      final var response =
          client
              .get()
              .uri(GET_UPDATES_PATH, Map.of("offset", offset))
              .retrieve()
              .body(UpdatesResponse.class);
      final var rawUpdates = Objects.requireNonNull(response).result();
      final var nextOffset = rawUpdates.isEmpty() ? offset : rawUpdates.getLast().updateId() + 1;
      final var updates =
          rawUpdates.stream().flatMap(update -> update.toTelegramUpdate().stream()).toList();
      return new TelegramUpdates(nextOffset, updates);
    } catch (final RestClientException exception) {
      throw translateException(exception);
    }
  }

  @Override
  public void notify(final String message) {
    post(SEND_MESSAGE_PATH, new SendMessageRequest(properties.chatId(), truncate(message), null));
  }

  @Override
  public void sendMessage(final String text) {
    post(SEND_MESSAGE_PATH, new SendMessageRequest(properties.adminChatId(), truncate(text), null));
  }

  @Override
  public void sendMessage(final String text, final List<List<InlineButton>> inlineKeyboard) {
    post(
        SEND_MESSAGE_PATH,
        new SendMessageRequest(
            properties.adminChatId(), truncate(text), new InlineKeyboardMarkup(inlineKeyboard)));
  }

  private String truncate(final String text) {
    final var limit = Math.min(text.length(), MAX_MESSAGE_LENGTH);
    final var endIndex =
        limit == MAX_MESSAGE_LENGTH && Character.isHighSurrogate(text.charAt(limit - 1))
            ? limit - 1
            : limit;
    return text.substring(0, endIndex);
  }

  @Override
  public void answerCallbackQuery(final String callbackQueryId) {
    post(ANSWER_CALLBACK_QUERY_PATH, new AnswerCallbackQueryRequest(callbackQueryId));
  }

  @Override
  public void setMyCommands(final List<BotCommand> commands) {
    post(SET_MY_COMMANDS_PATH, new SetMyCommandsRequest(commands));
  }

  @Override
  public BotProfile getMe() {
    try {
      final var response = client.get().uri(GET_ME_PATH).retrieve().body(GetMeResponse.class);
      if (response == null || !response.ok() || response.result() == null) {
        throw new TelegramNotificationFailedException();
      }
      return response.result();
    } catch (final RestClientException exception) {
      throw translateException(exception);
    }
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
      return isTransientStatus(responseException)
          ? new TelegramTemporarilyUnavailableException()
          : new TelegramNotificationFailedException();
    }
    return new TelegramTemporarilyUnavailableException();
  }

  private boolean isTransientStatus(final RestClientResponseException exception) {
    return exception.getStatusCode().is5xxServerError()
        || exception.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS;
  }

  record UpdatesResponse(List<UpdatePayload> result) {}

  record UpdatePayload(
      @JsonProperty("update_id") long updateId,
      @Nullable MessagePayload message,
      @Nullable @JsonProperty("callback_query") CallbackQueryPayload callbackQuery) {

    Optional<TelegramUpdate> toTelegramUpdate() {
      return Optional.ofNullable(message)
          .flatMap(msg -> msg.toTextUpdate(updateId))
          .or(() ->
              Optional.ofNullable(callbackQuery).flatMap(cb -> cb.toCallbackUpdate(updateId)));
    }
  }

  record MessagePayload(ChatPayload chat, @Nullable String text) {

    Optional<TelegramUpdate> toTextUpdate(final long updateId) {
      return Optional.ofNullable(text).map(value -> new TextUpdate(updateId, chat.id(), value));
    }
  }

  record CallbackQueryPayload(String id, @Nullable MessagePayload message, @Nullable String data) {

    Optional<TelegramUpdate> toCallbackUpdate(final long updateId) {
      if (message == null || data == null) {
        return Optional.empty();
      }
      return Optional.of(new CallbackUpdate(updateId, message.chat().id(), id, data));
    }
  }

  record ChatPayload(long id) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  record SendMessageRequest(
      @JsonProperty("chat_id") String chatId,
      String text,
      @Nullable @JsonProperty("reply_markup") InlineKeyboardMarkup replyMarkup) {}

  record InlineKeyboardMarkup(
      @JsonProperty("inline_keyboard") List<List<InlineButton>> inlineKeyboard) {}

  record AnswerCallbackQueryRequest(@JsonProperty("callback_query_id") String callbackQueryId) {}

  record SetMyCommandsRequest(List<BotCommand> commands) {}

  record GetMeResponse(boolean ok, @Nullable BotProfile result) {}
}
