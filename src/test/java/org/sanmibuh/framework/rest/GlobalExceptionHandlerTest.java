package org.sanmibuh.framework.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.adapter.HandlerNotFoundException;
import org.sanmibuh.ddd.domain.AggregateNotFoundException;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.DomainException;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.sanmibuh.framework.i18n.I18nAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.StubController.class)
@Import({RestAutoConfiguration.class, I18nAutoConfiguration.class})
@ContextConfiguration(classes = GlobalExceptionHandlerTest.StubController.class)
@ExtendWith(SoftAssertionsExtension.class)
class GlobalExceptionHandlerTest {

  @Autowired private MockMvc sut;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  @SneakyThrows
  void should_returnBadRequestWithDetail_whenDomainExceptionIsThrown() {
    final var response = performGet("/test/domain-exception");

    softly.then(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    softly.then(response.getContentAsString()).contains("Invalid lock id: 0");
  }

  @Test
  @SneakyThrows
  void should_returnNotFound_whenAggregateNotFoundExceptionIsThrown() {
    final var response = performGet("/test/aggregate-not-found");

    softly.then(response.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    softly.then(response.getContentAsString()).contains("StubAggregateRootId not found: 1");
  }

  @Test
  @SneakyThrows
  void should_returnServiceUnavailable_whenTransientIntegrationExceptionIsThrown() {
    final var response = performGet("/test/transient-integration-exception");

    then(response.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
  }

  @Test
  @SneakyThrows
  void should_returnInternalServerError_whenIntegrationExceptionIsThrown() {
    final var response = performGet("/test/integration-exception");

    then(response.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
  }

  @Test
  @SneakyThrows
  void should_return500_whenHandlerNotFoundExceptionIsThrown() {
    final var response = performGet("/test/handler-not-found");

    then(response.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
  }

  @Test
  @SneakyThrows
  void should_returnProblemDetailWithoutInternalDetails_whenUnhandledExceptionIsThrown() {
    final var response = performGet("/test/unexpected-exception");

    softly.then(response.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
    softly
        .then(response.getHeader(HttpHeaders.CONTENT_TYPE))
        .contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    softly.then(response.getContentAsString()).doesNotContain("StubUnexpectedException");
    softly.then(response.getContentAsString()).doesNotContain("something went wrong internally");
  }

  @SneakyThrows
  private MockHttpServletResponse performGet(final String path) {
    return sut.perform(get(path)).andReturn().getResponse();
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
