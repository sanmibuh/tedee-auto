package org.sanmibuh.tedee.lock.adapter.primary;

import java.util.List;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.springframework.web.client.RestClient;

final class TelegramBotClient implements TelegramBotGateway {

  private final TelegramProperties properties;
  private final RestClient client;

  TelegramBotClient(final RestClient.Builder builder, final TelegramProperties properties) {
    this.properties = properties;
    client = builder.baseUrl(properties.baseUrl() + "/bot" + properties.botToken()).build();
  }

  @Override
  public List<Update> getUpdates(final long offset) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void sendMessage(final String text) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void sendMessage(final String text, final List<List<InlineButton>> inlineKeyboard) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void answerCallbackQuery(final String callbackQueryId) {
    throw new UnsupportedOperationException();
  }
}
