package org.sanmibuh.framework.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.sanmibuh.ddd.adapter.HandlerNotFoundException;
import org.sanmibuh.ddd.domain.AggregateNotFoundException;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.DomainException;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.sanmibuh.tedee.bridge.adapter.secondary.rest.CallbackCommandApi;
import org.sanmibuh.tedee.bridge.adapter.secondary.rest.CallbackQueryApi;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(
    webEnvironment = RANDOM_PORT,
    classes = {TedeeAutomationApplication.class, GlobalExceptionHandlerTest.StubController.class},
    properties = {
      "sanmibuh.server.public-url=http://automation.local:8080",
      "sanmibuh.rest.tedee.base-url=http://bridge.local/v1.0",
      "sanmibuh.rest.tedee.api-key=secret-token",
      "sanmibuh.rest.tedee.callback-secret=callback-secret",
      "sanmibuh.telegram.bot-token=bot-token",
      "sanmibuh.telegram.chat-id=chat-id",
      "sanmibuh.telegram.admin-chat-id=admin-chat-id"
    })
@ExtendWith(SoftAssertionsExtension.class)
class GlobalExceptionHandlerTest {

  @LocalServerPort private int port;

  @MockitoBean(answers = Answers.RETURNS_MOCKS)
  private CallbackQueryApi callbackQueryApi;

  @MockitoBean(answers = Answers.RETURNS_MOCKS)
  private CallbackCommandApi callbackCommandApi;

  @MockitoBean(answers = Answers.RETURNS_MOCKS)
  private TelegramBotGateway telegramBotGateway;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  @SneakyThrows
  void should_returnBadRequestWithDetail_whenDomainExceptionIsThrown() {
    final var response = get("/test/domain-exception");

    softly.then(response.statusCode()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    softly.then(response.body()).contains("Invalid lock id: 0");
  }

  @Test
  @SneakyThrows
  void should_returnNotFound_whenAggregateNotFoundExceptionIsThrown() {
    final var response = get("/test/aggregate-not-found");

    softly.then(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND.value());
    softly.then(response.body()).contains("StubAggregateRootId not found: 1");
  }

  @Test
  @SneakyThrows
  void should_returnServiceUnavailable_whenTransientIntegrationExceptionIsThrown() {
    final var response = get("/test/transient-integration-exception");

    then(response.statusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
  }

  @Test
  @SneakyThrows
  void should_returnInternalServerError_whenIntegrationExceptionIsThrown() {
    final var response = get("/test/integration-exception");

    then(response.statusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
  }

  @Test
  @SneakyThrows
  void should_return500_whenHandlerNotFoundExceptionIsThrown() {
    final var response = get("/test/handler-not-found");

    then(response.statusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
  }

  @Test
  @SneakyThrows
  void should_returnProblemDetailWithoutInternalDetails_whenUnhandledExceptionIsThrown() {
    final var response = get("/test/unexpected-exception");

    softly.then(response.statusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
    softly
        .then(response.headers().firstValue(HttpHeaders.CONTENT_TYPE).orElse(""))
        .contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    softly.then(response.body()).doesNotContain("StubUnexpectedException");
    softly.then(response.body()).doesNotContain("something went wrong internally");
  }

  @SneakyThrows
  private HttpResponse<String> get(final String path) {
    final var request =
        HttpRequest.newBuilder().uri(URI.create("http://localhost:" + port + path)).GET().build();
    try (final var client = HttpClient.newHttpClient()) {
      return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
  }

  @RestController
  static class StubController {

    @GetMapping("/test/domain-exception")
    void throwDomainException() {
      throw new StubDomainException();
    }

    @GetMapping("/test/aggregate-not-found")
    void throwAggregateNotFoundException() {
      throw new AggregateNotFoundException(new StubAggregateRootId(1));
    }

    @GetMapping("/test/transient-integration-exception")
    void throwTransientIntegrationException() {
      throw new StubTransientIntegrationException();
    }

    @GetMapping("/test/integration-exception")
    void throwIntegrationException() {
      throw new StubIntegrationException();
    }

    @GetMapping("/test/handler-not-found")
    void throwHandlerNotFoundException() {
      throw new HandlerNotFoundException(String.class);
    }

    @GetMapping("/test/unexpected-exception")
    void throwUnexpectedException() {
      throw new StubUnexpectedException();
    }

    record StubAggregateRootId(Integer value) implements AggregateRootId<Integer> {}

    static class StubDomainException extends DomainException {

      StubDomainException() {
        super("lock.id.invalid", 0);
      }
    }

    static class StubIntegrationException extends IntegrationException {

      StubIntegrationException() {
        super("integration failed");
      }
    }

    static class StubTransientIntegrationException extends TransientIntegrationException {

      StubTransientIntegrationException() {
        super("integration temporarily unavailable");
      }
    }

    static class StubUnexpectedException extends RuntimeException {

      StubUnexpectedException() {
        super("something went wrong internally");
      }
    }
  }
}
