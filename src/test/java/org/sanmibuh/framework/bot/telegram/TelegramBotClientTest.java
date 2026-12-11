package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.sanmibuh.framework.observability.IntegrationMetricsAssert.thenIntegrationMetrics;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.BotCommand;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.BotProfile;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.InlineButton;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate.CallbackUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdate.TextUpdate;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.TelegramUpdates;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.telegram.TelegramNotificationConfiguration;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.observability.IntegrationMetricsConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest(excludeAutoConfiguration = TelegramNotificationConfiguration.class)
@Import({TelegramBotConfiguration.class, IntegrationMetricsConfiguration.class})
@ContextConfiguration(
    classes = {TelegramBotConfiguration.class, IntegrationMetricsConfiguration.class})
@TestPropertySource(
    properties = {
      "sanmibuh.telegram.base-url=http://telegram.local",
      "sanmibuh.telegram.bot-token=bot-token",
      "sanmibuh.telegram.chat-id=chat-id",
      "sanmibuh.telegram.admin-chat-id=administrator-chat-id",
      "sanmibuh.telegram.retry.max-retries=2",
      "sanmibuh.telegram.retry.initial-interval=1",
      "sanmibuh.telegram.retry.multiplier=1",
      "sanmibuh.telegram.retry.max-interval=1"
    })
class TelegramBotClientTest {

  private static final int MAX_RETRIES = 2;
  private static final int RETRY_ATTEMPTS = MAX_RETRIES + 1;
  private static final String BASE_BOT_URL = "http://telegram.local/botbot-token";
  private static final String SEND_MESSAGE_URL = BASE_BOT_URL + "/sendMessage";
  private static final String ANSWER_CALLBACK_URL = BASE_BOT_URL + "/answerCallbackQuery";
  private static final String SET_MY_COMMANDS_URL = BASE_BOT_URL + "/setMyCommands";
  private static final String GET_UPDATES_URL = BASE_BOT_URL + "/getUpdates?offset=10";
  private static final String GET_ME_URL = BASE_BOT_URL + "/getMe";

  @MockitoBean private CommandBus commandBus;

  @MockitoBean private LocalizedMessages localizedMessages;

  @MockitoBean private Clock clock;

  @MockitoBean private TaskScheduler taskScheduler;

  @MockitoBean private TelegramLifecycleNotifier telegramLifecycleNotifier;

  @Autowired private TelegramBotGateway sut;

  @Autowired private MockRestServiceServer server;

  @Autowired private MeterRegistry meterRegistry;

  @BeforeEach
  void clearMetrics() {
    meterRegistry.clear();
  }

  @Nested
  class GettingUpdates {

    @Test
    void should_returnMappedUpdatesAndAdvanceOffsetPastIgnoredUpdates_whenPollingTelegram() {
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
                      },
                      {
                        "update_id": 11,
                        "callback_query": {
                          "id": "cb-1",
                          "message": {
                            "chat": {
                              "id": 999
                            }
                          },
                          "data": "lock:42"
                        }
                      },
                      {
                        "update_id": 12
                      },
                      {
                        "update_id": 13,
                        "message": {
                          "chat": {
                            "id": 999
                          }
                        }
                      },
                      {
                        "update_id": 14,
                        "callback_query": {
                          "id": "cb-2",
                          "data": "lock:42"
                        }
                      },
                      {
                        "update_id": 15,
                        "callback_query": {
                          "id": "cb-3",
                          "message": {
                            "chat": {
                              "id": 999
                            }
                          }
                        }
                      }
                    ]
                  }
                  """,
                  MediaType.APPLICATION_JSON));

      final var updates = sut.getUpdates(10L);

      server.verify();
      then(updates)
          .isEqualTo(
              new TelegramUpdates(
                  16L,
                  List.of(
                      new TextUpdate(10L, 999L, "/schedule"),
                      new CallbackUpdate(11L, 999L, "cb-1", "lock:42"))));
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "getUpdates")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }

    @Test
    void should_keepCurrentOffset_whenNoUpdatesAreReturned() {
      server
          .expect(requestTo(GET_UPDATES_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  {
                    "ok": true,
                    "result": []
                  }
                  """,
                  MediaType.APPLICATION_JSON));

      final var updates = sut.getUpdates(10L);

      server.verify();
      then(updates).isEqualTo(new TelegramUpdates(10L, List.of()));
    }
  }

  @Nested
  class Notifying {

    @Test
    void should_postMessageToConfiguredChat_whenNotifying() {
      server
          .expect(requestTo(SEND_MESSAGE_URL))
          .andExpect(method(HttpMethod.POST))
          .andExpect(
              content()
                  .json(
                      """
                      {
                        "chat_id": "chat-id",
                        "text": "Lock closed"
                      }
                      """,
                      STRICT))
          .andRespond(withNoContent());

      sut.notify("Lock closed");

      server.verify();
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "notify")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }

    @ParameterizedTest
    @MethodSource(
        "org.sanmibuh.framework.bot.telegram.TelegramBotClientTest$SendingMessage#overlongMessages")
    void
        should_truncateTextWithoutSplittingSurrogatePair_whenNotifyingMessageExceedingTelegramLimit(
            final String input, final String expectedText) {
      server
          .expect(requestTo(SEND_MESSAGE_URL))
          .andExpect(method(HttpMethod.POST))
          .andExpect(
              content()
                  .json(
                      """
                      {
                        "chat_id": "chat-id",
                        "text": "%s"
                      }
                      """
                          .formatted(expectedText),
                      STRICT))
          .andRespond(withNoContent());

      sut.notify(input);

      server.verify();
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
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "sendMessage")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }

    @ParameterizedTest
    @MethodSource("overlongMessages")
    void should_truncateTextWithoutSplittingSurrogatePair_whenSendingMessageExceedingTelegramLimit(
        final String input, final String expectedText) {
      server
          .expect(requestTo(SEND_MESSAGE_URL))
          .andExpect(method(HttpMethod.POST))
          .andExpect(
              content()
                  .json(
                      """
                      {
                        "chat_id": "administrator-chat-id",
                        "text": "%s"
                      }
                      """
                          .formatted(expectedText),
                      STRICT))
          .andRespond(withNoContent());

      sut.sendMessage(input);

      server.verify();
    }

    static Stream<Arguments> overlongMessages() {
      return Stream.of(
          Arguments.of(Named.of("ASCII text", "x".repeat(5000)), "x".repeat(4096)),
          Arguments.of(
              Named.of(
                  "surrogate pair at limit boundary", "x".repeat(4095) + "🚨" + "y".repeat(50)),
              "x".repeat(4095)));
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
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "sendMessage")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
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
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "answerCallbackQuery")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }
  }

  @Nested
  class SettingMyCommands {

    @Test
    void should_postCommands_whenSettingMyCommands() {
      server
          .expect(requestTo(SET_MY_COMMANDS_URL))
          .andExpect(method(HttpMethod.POST))
          .andExpect(
              content()
                  .json(
                      """
                      {
                        "commands": [
                          {
                            "command": "schedule",
                            "description": "Manage lock schedules"
                          }
                        ]
                      }
                      """,
                      STRICT))
          .andRespond(withNoContent());

      sut.setMyCommands(List.of(new BotCommand("schedule", "Manage lock schedules")));

      server.verify();
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "setMyCommands")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }
  }

  @Nested
  class GettingMe {

    @Test
    void should_returnBotProfile_whenGettingMe() {
      server
          .expect(requestTo(GET_ME_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  {
                    "ok": true,
                    "result": {
                      "id": 123456,
                      "is_bot": true,
                      "username": "tedee_auto_bot"
                    }
                  }
                  """,
                  MediaType.APPLICATION_JSON));

      final var profile = sut.getMe();

      server.verify();
      then(profile).isEqualTo(new BotProfile(123456L, "tedee_auto_bot"));
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "getMe")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
          """
          {
            "ok": false
          }
          """,
          """
          {
            "ok": true
          }
          """
        })
    void should_throwIntegrationException_whenGetMeReturnsInvalidPayload(final String body) {
      server
          .expect(requestTo(GET_ME_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

      thenThrownBy(() -> sut.getMe()).isInstanceOf(IntegrationException.class).hasNoCause();

      server.verify();
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "getMe")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(0)
          .hasTransientFailures(0)
          .hasPermanentFailures(1);
    }

    @Test
    void should_throwIntegrationException_whenGetMeReturnsEmptyBody() {
      server
          .expect(requestTo(GET_ME_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(withNoContent());

      thenThrownBy(() -> sut.getMe()).isInstanceOf(IntegrationException.class).hasNoCause();

      server.verify();
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "getMe")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(0)
          .hasTransientFailures(0)
          .hasPermanentFailures(1);
    }
  }

  @Nested
  class ErrorHandlingAndRetries {

    @ParameterizedTest
    @EnumSource(Operation.class)
    void should_translateToIntegrationException_whenTelegramRejectsRequest(
        final Operation operation) {
      server
          .expect(requestTo(operation.url))
          .andExpect(method(operation.method))
          .andRespond(withStatus(HttpStatus.BAD_REQUEST));

      thenThrownBy(() -> operation.call.accept(sut))
          .isInstanceOf(IntegrationException.class)
          .hasNoCause();

      server.verify();
      thenIntegrationMetrics(
              meterRegistry, TelegramProperties.INTEGRATION, operation.metricOperation)
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(0)
          .hasTransientFailures(0)
          .hasPermanentFailures(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 502, 503, 504})
    void
        should_retryAndTranslateToTransientIntegrationException_whenTelegramRespondsWithServerError(
            final int statusCode) {
      server
          .expect(times(RETRY_ATTEMPTS), requestTo(SEND_MESSAGE_URL))
          .andExpect(method(HttpMethod.POST))
          .andRespond(withStatus(HttpStatus.valueOf(statusCode)));

      thenThrownBy(() -> sut.sendMessage("Schedule updated"))
          .isInstanceOf(TransientIntegrationException.class);

      server.verify();
      thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, "sendMessage")
          .hasAttempts(RETRY_ATTEMPTS)
          .hasRetries(MAX_RETRIES)
          .hasSuccesses(0)
          .hasTransientFailures(RETRY_ATTEMPTS)
          .hasPermanentFailures(0);
    }

    @ParameterizedTest
    @EnumSource(Operation.class)
    void should_retryAndTranslateToTransientIntegrationException_whenTelegramIsUnreachable(
        final Operation operation) {
      server
          .expect(times(RETRY_ATTEMPTS), requestTo(operation.url))
          .andExpect(method(operation.method))
          .andRespond(withException(new IOException("Telegram unreachable")));

      thenThrownBy(() -> operation.call.accept(sut))
          .isInstanceOf(TransientIntegrationException.class);

      server.verify();
      thenIntegrationMetrics(
              meterRegistry, TelegramProperties.INTEGRATION, operation.metricOperation)
          .hasAttempts(RETRY_ATTEMPTS)
          .hasRetries(MAX_RETRIES)
          .hasSuccesses(0)
          .hasTransientFailures(RETRY_ATTEMPTS)
          .hasPermanentFailures(0);
    }
  }

  @RequiredArgsConstructor
  enum Operation {
    GET_UPDATES(
        "getUpdates",
        HttpMethod.GET,
        TelegramBotClientTest.GET_UPDATES_URL,
        gateway -> gateway.getUpdates(10L)),
    NOTIFY(
        "notify",
        HttpMethod.POST,
        TelegramBotClientTest.SEND_MESSAGE_URL,
        gateway -> gateway.notify("Lock closed")),
    SEND_MESSAGE(
        "sendMessage",
        HttpMethod.POST,
        TelegramBotClientTest.SEND_MESSAGE_URL,
        gateway -> gateway.sendMessage("Schedule updated")),
    ANSWER_CALLBACK(
        "answerCallbackQuery",
        HttpMethod.POST,
        TelegramBotClientTest.ANSWER_CALLBACK_URL,
        gateway -> gateway.answerCallbackQuery("cb-123")),
    SET_MY_COMMANDS(
        "setMyCommands",
        HttpMethod.POST,
        TelegramBotClientTest.SET_MY_COMMANDS_URL,
        gateway ->
            gateway.setMyCommands(List.of(new BotCommand("schedule", "Manage lock schedules")))),
    GET_ME("getMe", HttpMethod.GET, TelegramBotClientTest.GET_ME_URL, TelegramBotGateway::getMe);

    private final String metricOperation;
    private final HttpMethod method;
    private final String url;
    private final Consumer<TelegramBotGateway> call;
  }
}
