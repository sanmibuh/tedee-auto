package org.sanmibuh.tedee.lock.adapter.primary;

import static org.assertj.core.api.BDDAssertions.then;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.notifier.telegram.TelegramNotificationConfiguration;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Chat;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.InlineButton;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Message;
import org.sanmibuh.tedee.lock.adapter.primary.TelegramBotGateway.Update;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest(excludeAutoConfiguration = TelegramNotificationConfiguration.class)
@Import(TelegramBotConfiguration.class)
@ContextConfiguration(classes = TelegramBotConfiguration.class)
@TestPropertySource(
    properties = {
      "sanmibuh.notification.telegram.base-url=http://telegram.local",
      "sanmibuh.notification.telegram.bot-token=bot-token",
      "sanmibuh.notification.telegram.chat-id=chat-id",
      "sanmibuh.notification.telegram.admin-chat-id=administrator-chat-id",
      "sanmibuh.notification.telegram.retry.max-retries=2",
      "sanmibuh.notification.telegram.retry.initial-interval=1",
      "sanmibuh.notification.telegram.retry.multiplier=1",
      "sanmibuh.notification.telegram.retry.max-interval=1"
    })
class TelegramBotClientTest {

  private static final String BASE_BOT_URL = "http://telegram.local/botbot-token";
  private static final String SEND_MESSAGE_URL = BASE_BOT_URL + "/sendMessage";
  private static final String ANSWER_CALLBACK_URL = BASE_BOT_URL + "/answerCallbackQuery";
  private static final String GET_UPDATES_URL = BASE_BOT_URL + "/getUpdates?offset=10";

  @Autowired private TelegramBotGateway sut;

  @Autowired private MockRestServiceServer server;

  @Nested
  class GettingUpdates {

    @Test
    void should_returnUpdates_whenPollingTelegram() {
      server
          .expect(requestTo(GET_UPDATES_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  {
                    "ok": true,
                    "result": [
                      {
                        "update_id": 10,
                        "message": {
                          "chat": {
                            "id": 999
                          },
                          "text": "/schedule"
                        }
                      }
                    ]
                  }
                  """,
                  MediaType.APPLICATION_JSON));

      final var updates = sut.getUpdates(10L);

      server.verify();
      then(updates)
          .containsExactly(new Update(10L, new Message(new Chat(999L), "/schedule"), null));
    }
  }

  @Nested
  class SendingMessage {

    @Test
    void should_postMessageToAdminChat_whenSendingMessage() {
      server
          .expect(requestTo(SEND_MESSAGE_URL))
          .andExpect(method(HttpMethod.POST))
          .andExpect(
              content()
                  .json(
                      """
                      {
                        "chat_id": "administrator-chat-id",
                        "text": "Schedule updated"
                      }
                      """,
                      STRICT))
          .andRespond(withNoContent());

      sut.sendMessage("Schedule updated");

      server.verify();
    }

    @Test
    void should_postMessageWithInlineKeyboardToAdminChat_whenSendingMessageWithKeyboard() {
      server
          .expect(requestTo(SEND_MESSAGE_URL))
          .andExpect(method(HttpMethod.POST))
          .andExpect(
              content()
                  .json(
                      """
                      {
                        "chat_id": "administrator-chat-id",
                        "text": "Select a lock:",
                        "reply_markup": {
                          "inline_keyboard": [
                            [
                              {
                                "text": "Front door",
                                "callback_data": "lock:42"
                              }
                            ]
                          ]
                        }
                      }
                      """,
                      STRICT))
          .andRespond(withNoContent());

      sut.sendMessage(
          "Select a lock:", List.of(List.of(new InlineButton("Front door", "lock:42"))));

      server.verify();
    }
  }

  @Nested
  class AnsweringCallbackQuery {

    @Test
    void should_postCallbackQueryId_whenAnsweringCallbackQuery() {
      server
          .expect(requestTo(ANSWER_CALLBACK_URL))
          .andExpect(method(HttpMethod.POST))
          .andExpect(
              content()
                  .json(
                      """
                      {
                        "callback_query_id": "cb-123"
                      }
                      """,
                      STRICT))
          .andRespond(withNoContent());

      sut.answerCallbackQuery("cb-123");

      server.verify();
    }
  }
}
