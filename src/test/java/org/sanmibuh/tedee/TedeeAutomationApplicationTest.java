package org.sanmibuh.tedee;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.tedee.bridge.client.model.BridgeDetails;
import com.tedee.bridge.client.model.BridgeDetails.IsConnectedEnum;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.BDDMockito;
import org.sanmibuh.ddd.adapter.TransactionalCommandBus;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.bot.telegram.TelegramBotCommandRegistrar;
import org.sanmibuh.framework.bot.telegram.TelegramBotPoller;
import org.sanmibuh.framework.bot.telegram.TelegramCommand;
import org.sanmibuh.framework.bot.telegram.TelegramGateway;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.BotProfile;
import org.sanmibuh.framework.bot.telegram.TelegramLifecycleNotifier;
import org.sanmibuh.framework.bot.telegram.TelegramLogAppender;
import org.sanmibuh.framework.health.HealthTelegramCommand;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.framework.notifier.telegram.TelegramNotificationFailedException;
import org.sanmibuh.framework.notifier.telegram.TelegramTemporarilyUnavailableException;
import org.sanmibuh.tedee.bridge.adapter.secondary.rest.BridgeGateway;
import org.sanmibuh.tedee.bridge.adapter.secondary.rest.CallbackCommandApi;
import org.sanmibuh.tedee.bridge.adapter.secondary.rest.CallbackQueryApi;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeTemporarilyUnavailableException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.context.bean.override.mockito.MockReset;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(
    webEnvironment = RANDOM_PORT,
    properties = {
      "sanmibuh.server.public-url=http://automation.local:8080",
      "sanmibuh.rest.tedee.base-url=http://bridge.local/v1.0",
      "sanmibuh.rest.tedee.api-key=secret-token",
      "sanmibuh.rest.tedee.callback-secret=callback-secret",
      "sanmibuh.telegram.base-url=http://localhost:1",
      "sanmibuh.telegram.bot-token=bot-token",
      "sanmibuh.telegram.chat-id=chat-id",
      "sanmibuh.telegram.admin-chat-id=admin-chat-id",
      "sanmibuh.telegram.retry.max-retries=0"
    })
@ExtendWith(SoftAssertionsExtension.class)
class TedeeAutomationApplicationTest {

  @LocalServerPort private int port;

  @Autowired private CommandBus commandBus;

  @Autowired private Notifier notifier;

  @Autowired private TelegramBotPoller telegramBotPoller;

  @Autowired private TelegramBotCommandRegistrar telegramBotCommandRegistrar;

  @Autowired private TelegramLogAppender telegramLogAppender;

  @Autowired private TelegramLifecycleNotifier telegramLifecycleNotifier;

  @Autowired private HealthTelegramCommand healthTelegramCommand;

  @Autowired private List<TelegramCommand> telegramCommands;

  @Autowired private TaskScheduler taskScheduler;

  @MockitoBean(answers = Answers.RETURNS_MOCKS, reset = MockReset.NONE)
  private CallbackQueryApi callbackQueryApi;

  @MockitoBean(answers = Answers.RETURNS_MOCKS, reset = MockReset.NONE)
  private CallbackCommandApi callbackCommandApi;

  @MockitoSpyBean private TelegramGateway telegramGateway;

  @MockitoBean private BridgeGateway bridgeGateway;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_wireTheTransactionalCommandBus_whenApplicationStarts() {
    then(commandBus).isInstanceOf(TransactionalCommandBus.class);
  }

  @Test
  void should_wireTelegramNotifier_whenApplicationStarts() {
    then(notifier).isNotNull();
  }

  @Test
  void should_wireTelegramBotPoller_whenApplicationStarts() {
    then(telegramBotPoller).isNotNull();
  }

  @Test
  void should_wireTelegramBotCommandRegistrar_whenApplicationStarts() {
    then(telegramBotCommandRegistrar).isNotNull();
  }

  @Test
  void should_wireTelegramLogAppender_whenApplicationStarts() {
    then(telegramLogAppender).isNotNull();
  }

  @Test
  void should_wireTelegramLifecycleNotifier_whenApplicationStarts() {
    then(telegramLifecycleNotifier).isNotNull();
  }

  @Test
  void should_wireHealthTelegramCommand_whenApplicationStarts() {
    then(healthTelegramCommand).isNotNull();
  }

  @Test
  void should_discoverMetricsTelegramCommand_whenApplicationStarts() {
    then(telegramCommands.stream().map(TelegramCommand::command).toList()).contains("metrics");
  }

  @Test
  @SneakyThrows
  @SuppressWarnings("FutureReturnValueIgnored")
  void should_executeScheduledTasksOnVirtualThreads_whenApplicationStarts() {
    final var virtualThread = new CompletableFuture<Boolean>();

    taskScheduler.schedule(
        () -> virtualThread.complete(Thread.currentThread().isVirtual()), Instant.now());

    then(virtualThread.get(5, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void should_registerBridgeCallback_whenApplicationStarts() {
    BDDMockito.then(callbackQueryApi).should().getCallbacks();
    BDDMockito.then(callbackCommandApi).should().createCallback(any());
  }

  @Test
  void should_returnUpForLiveness_whenExternalDependenciesAreUnavailable() {
    given(bridgeGateway.getDetails())
        .willThrow(new BridgeTemporarilyUnavailableException(new IOException("down")));
    willThrow(new TelegramTemporarilyUnavailableException()).given(telegramGateway).getMe();

    final var response = get("/actuator/health/liveness");

    softly.then(response.statusCode()).isEqualTo(200);
    softly
        .then(response.body())
        .contains(
            """
            "status":"UP"\
            """,
            """
            "livenessState"\
            """)
        .doesNotContain("tedeeBridge", "telegram");
  }

  @Test
  void should_returnUpForReadiness_whenDependenciesAreHealthy() {
    given(bridgeGateway.getDetails())
        .willReturn(new BridgeDetails().name("Bridge-8C14").isConnected(IsConnectedEnum.NUMBER_1));
    willReturn(new BotProfile(123456L, "tedee_auto_bot")).given(telegramGateway).getMe();

    final var response = get("/actuator/health/readiness");

    softly.then(response.statusCode()).isEqualTo(200);
    softly
        .then(response.body())
        .contains(
            """
            "status":"UP"\
            """,
            """
            "readinessState"\
            """,
            """
            "db"\
            """,
            """
            "tedeeBridge"\
            """,
            """
            "telegram"\
            """);
  }

  @Test
  void should_return503OutOfServiceForReadiness_whenDependencyHasTransientFailure() {
    given(bridgeGateway.getDetails())
        .willThrow(new BridgeTemporarilyUnavailableException(new IOException("down")));
    willReturn(new BotProfile(123456L, "tedee_auto_bot")).given(telegramGateway).getMe();

    final var response = get("/actuator/health/readiness");

    softly.then(response.statusCode()).isEqualTo(503);
    softly
        .then(response.body())
        .contains(
            """
            "status":"OUT_OF_SERVICE"\
            """,
            """
            "tedeeBridge"\
            """);
  }

  @Test
  void should_return503DownForReadiness_whenDependencyHasPermanentFailure() {
    given(bridgeGateway.getDetails())
        .willReturn(new BridgeDetails().name("Bridge-8C14").isConnected(IsConnectedEnum.NUMBER_1));
    willThrow(new TelegramNotificationFailedException()).given(telegramGateway).getMe();

    final var response = get("/actuator/health/readiness");

    softly.then(response.statusCode()).isEqualTo(503);
    softly
        .then(response.body())
        .contains(
            """
            "status":"DOWN"\
            """,
            """
            "telegram"\
            """);
  }

  @Test
  void should_exposeIntegrationMetricsThroughActuator_whenIntegrationsAreInvoked() {
    thenThrownBy(() -> telegramGateway.notify("Lock closed"))
        .isInstanceOf(TelegramTemporarilyUnavailableException.class);

    final var metricsList = get("/actuator/metrics");
    final var telegramAttempts =
        get(
            "/actuator/metrics/sanmibuh.integration.attempts?tag=integration:telegram&tag=operation:notify");

    softly.then(metricsList.statusCode()).isEqualTo(200);
    softly
        .then(metricsList.body())
        .contains(
            "sanmibuh.integration.attempts",
            "sanmibuh.integration.retries",
            "sanmibuh.integration.success",
            "sanmibuh.integration.failures.transient",
            "sanmibuh.integration.failures.permanent");
    softly.then(telegramAttempts.statusCode()).isEqualTo(200);
    softly
        .then(telegramAttempts.body())
        .contains(
            """
            "name":"sanmibuh.integration.attempts"\
            """);
  }

  @Test
  void should_notExposeHttpClientMetricsWithBotToken_whenTelegramIsInvoked() {
    thenThrownBy(() -> telegramGateway.notify("Lock closed"))
        .isInstanceOf(TelegramTemporarilyUnavailableException.class);

    final var httpClientMetrics = get("/actuator/metrics/http.client.requests");

    softly.then(httpClientMetrics.statusCode()).isEqualTo(200);
    softly
        .then(httpClientMetrics.body())
        .contains("/bot{botToken}/sendMessage")
        .doesNotContain("bot-token");
  }

  @SneakyThrows
  private HttpResponse<String> get(final String path) {
    final var request =
        HttpRequest.newBuilder().uri(URI.create("http://localhost:" + port + path)).GET().build();
    try (final var client = HttpClient.newHttpClient()) {
      return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
  }
}
