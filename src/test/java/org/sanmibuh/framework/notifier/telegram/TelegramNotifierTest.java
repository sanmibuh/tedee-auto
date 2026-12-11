package org.sanmibuh.framework.notifier.telegram;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.sanmibuh.framework.observability.IntegrationMetricsAssert.thenIntegrationMetrics;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.framework.bot.telegram.TelegramBotConfiguration;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.framework.observability.IntegrationMetricsConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest(excludeAutoConfiguration = TelegramBotConfiguration.class)
@Import({TelegramNotificationConfiguration.class, IntegrationMetricsConfiguration.class})
@ContextConfiguration(
    classes = {TelegramNotificationConfiguration.class, IntegrationMetricsConfiguration.class})
@TestPropertySource(
    properties = {
      "sanmibuh.telegram.base-url=http://telegram.local",
      "sanmibuh.telegram.bot-token=bot-token",
      "sanmibuh.telegram.chat-id=chat-id",
      "sanmibuh.telegram.admin-chat-id=administrator-chat-id",
      "sanmibuh.notification.telegram.retry.max-retries=2",
      "sanmibuh.notification.telegram.retry.initial-interval=1",
      "sanmibuh.notification.telegram.retry.multiplier=1",
      "sanmibuh.notification.telegram.retry.max-interval=1"
    })
class TelegramNotifierTest {

  private static final String MESSAGE = "Lock closed";
  private static final int MAX_RETRIES = 2;
  private static final int RETRY_ATTEMPTS = MAX_RETRIES + 1;
  private static final String SEND_MESSAGE_URL = "http://telegram.local/botbot-token/sendMessage";
  private static final String NOTIFY = "notify";

  @Autowired private Notifier sut;

  @Autowired private MockRestServiceServer server;

  @Autowired private MeterRegistry meterRegistry;

  @BeforeEach
  void clearMetrics() {
    meterRegistry.clear();
  }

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
                    """))
        .andRespond(withNoContent());

    sut.notify(MESSAGE);

    server.verify();
    thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, NOTIFY)
        .hasAttempts(1)
        .hasRetries(0)
        .hasSuccesses(1)
        .hasTransientFailures(0)
        .hasPermanentFailures(0);
  }

  @Test
  void should_translateToIntegrationException_whenTelegramRejectsMessage() {
    server
        .expect(requestTo(SEND_MESSAGE_URL))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withStatus(HttpStatus.BAD_REQUEST));

    thenThrownBy(() -> sut.notify(MESSAGE)).isInstanceOf(IntegrationException.class).hasNoCause();

    server.verify();
    thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, NOTIFY)
        .hasAttempts(1)
        .hasRetries(0)
        .hasSuccesses(0)
        .hasTransientFailures(0)
        .hasPermanentFailures(1);
  }

  @Test
  void should_retryTransientFailure_whenTelegramIsUnavailable() {
    server
        .expect(times(RETRY_ATTEMPTS), requestTo(SEND_MESSAGE_URL))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

    thenThrownBy(() -> sut.notify(MESSAGE)).isInstanceOf(TransientIntegrationException.class);

    server.verify();
    thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, NOTIFY)
        .hasAttempts(RETRY_ATTEMPTS)
        .hasRetries(MAX_RETRIES)
        .hasSuccesses(0)
        .hasTransientFailures(RETRY_ATTEMPTS)
        .hasPermanentFailures(0);
  }

  @ParameterizedTest
  @ValueSource(ints = {429, 500, 502, 503, 504})
  void should_translateToTransientIntegrationException_whenTelegramRespondsWithServerError(
      final int statusCode) {
    server
        .expect(times(RETRY_ATTEMPTS), requestTo(SEND_MESSAGE_URL))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withStatus(HttpStatus.valueOf(statusCode)));

    thenThrownBy(() -> sut.notify(MESSAGE)).isInstanceOf(TransientIntegrationException.class);

    server.verify();
    thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, NOTIFY)
        .hasAttempts(RETRY_ATTEMPTS)
        .hasRetries(MAX_RETRIES)
        .hasSuccesses(0)
        .hasTransientFailures(RETRY_ATTEMPTS)
        .hasPermanentFailures(0);
  }

  @Test
  void should_translateToTransientIntegrationException_whenTelegramIsUnreachable() {
    server
        .expect(times(RETRY_ATTEMPTS), requestTo(SEND_MESSAGE_URL))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withException(new IOException("Telegram unreachable")));

    thenThrownBy(() -> sut.notify(MESSAGE)).isInstanceOf(TransientIntegrationException.class);

    server.verify();
    thenIntegrationMetrics(meterRegistry, TelegramProperties.INTEGRATION, NOTIFY)
        .hasAttempts(RETRY_ATTEMPTS)
        .hasRetries(MAX_RETRIES)
        .hasSuccesses(0)
        .hasTransientFailures(RETRY_ATTEMPTS)
        .hasPermanentFailures(0);
  }
}
