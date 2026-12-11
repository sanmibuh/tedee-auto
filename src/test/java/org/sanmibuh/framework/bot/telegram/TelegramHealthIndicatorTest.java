package org.sanmibuh.framework.bot.telegram;

import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.time.Clock;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.telegram.TelegramNotificationConfiguration;
import org.sanmibuh.framework.notifier.telegram.TelegramNotificationFailedException;
import org.sanmibuh.framework.notifier.telegram.TelegramTemporarilyUnavailableException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Status;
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
@Import(TelegramBotConfiguration.class)
@ContextConfiguration(classes = TelegramBotConfiguration.class)
@TestPropertySource(
    properties = {
      "sanmibuh.telegram.base-url=http://telegram.local",
      "sanmibuh.telegram.bot-token=" + TelegramHealthIndicatorTest.BOT_TOKEN,
      "sanmibuh.telegram.chat-id=chat-id",
      "sanmibuh.telegram.admin-chat-id=administrator-chat-id",
      "sanmibuh.bot.telegram.retry.max-retries=2",
      "sanmibuh.bot.telegram.retry.initial-interval=1",
      "sanmibuh.bot.telegram.retry.multiplier=1",
      "sanmibuh.bot.telegram.retry.max-interval=1"
    })
@ExtendWith(SoftAssertionsExtension.class)
class TelegramHealthIndicatorTest {

  static final String BOT_TOKEN = "secret-bot-token";
  private static final int RETRY_ATTEMPTS = 3;
  private static final String GET_ME_URL = "http://telegram.local/bot" + BOT_TOKEN + "/getMe";

  @MockitoBean private CommandBus commandBus;

  @MockitoBean private LocalizedMessages localizedMessages;

  @MockitoBean private Clock clock;

  @MockitoBean private TaskScheduler taskScheduler;

  @MockitoBean private TelegramLifecycleNotifier telegramLifecycleNotifier;

  @Autowired private TelegramHealthIndicator sut;

  @Autowired private MockRestServiceServer server;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_reportUpWithUsername_whenTelegramReturnsBotProfile() {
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

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.UP);
    softly.then(health.getDetails()).containsEntry("username", "tedee_auto_bot");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        """
        {
          "ok": true,
          "result": {
            "id": 123456
          }
        }
        """,
        """
        {
          "ok": true,
          "result": {
            "id": 123456,
            "username": null
          }
        }
        """,
        """
        {
          "ok": true,
          "result": {
            "id": 123456,
            "username": ""
          }
        }
        """,
        """
        {
          "ok": true,
          "result": {
            "id": 123456,
            "username": "  "
          }
        }
        """
      })
  void should_omitUsername_whenBotProfileHasNoUsableUsername(final String body) {
    server
        .expect(requestTo(GET_ME_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.UP);
    softly.then(health.getDetails()).doesNotContainKey("username");
  }

  @ParameterizedTest
  @ValueSource(ints = {429, 500, 502, 503, 504})
  void should_retryThenReportOutOfServiceWithoutLeakingBotToken_whenTelegramRespondsWithServerError(
      final int statusCode) {
    server
        .expect(times(RETRY_ATTEMPTS), requestTo(GET_ME_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withStatus(HttpStatus.valueOf(statusCode)));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(TelegramTemporarilyUnavailableException.class.getName())
        .doesNotContain(BOT_TOKEN);
  }

  @Test
  void should_retryThenReportOutOfServiceWithoutLeakingBotToken_whenTelegramIsUnreachable() {
    server
        .expect(times(RETRY_ATTEMPTS), requestTo(GET_ME_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withException(new IOException("Telegram unreachable")));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(TelegramTemporarilyUnavailableException.class.getName())
        .doesNotContain(BOT_TOKEN);
  }

  @Test
  void should_retryUntilUp_whenTelegramRespondsWithTransientErrorThenRecovers() {
    server
        .expect(requestTo(GET_ME_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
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
                    "username": "tedee_auto_bot"
                  }
                }
                """,
                MediaType.APPLICATION_JSON));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.UP);
    softly.then(health.getDetails()).containsEntry("username", "tedee_auto_bot");
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 401, 403, 404})
  void should_reportDownWithoutRetryingAndWithoutLeakingBotToken_whenTelegramRejectsRequest(
      final int statusCode) {
    server
        .expect(once(), requestTo(GET_ME_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withStatus(HttpStatus.valueOf(statusCode)));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.DOWN);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(TelegramNotificationFailedException.class.getName())
        .doesNotContain(BOT_TOKEN);
  }

  @Test
  void should_reportDownWithoutRetrying_whenTelegramReturnsNotOk() {
    server
        .expect(once(), requestTo(GET_ME_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                """
                {
                  "ok": false
                }
                """,
                MediaType.APPLICATION_JSON));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.DOWN);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(TelegramNotificationFailedException.class.getName());
  }
}
