package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import static org.mockito.BDDMockito.given;
import static org.sanmibuh.framework.observability.IntegrationMetricsAssert.thenIntegrationMetrics;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.time.Clock;
import java.util.stream.Stream;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.framework.observability.IntegrationMetricsConfiguration;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeOperationFailedException;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeTemporarilyUnavailableException;
import org.sanmibuh.tedee.rest.TedeeInfrastructureConfiguration;
import org.sanmibuh.tedee.rest.TedeeProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest
@Import({
  TedeeBridgeHealthConfiguration.class,
  TedeeInfrastructureConfiguration.class,
  IntegrationMetricsConfiguration.class
})
@TestPropertySource(
    properties = {
      "sanmibuh.rest.tedee.base-url=" + TedeeBridgeHealthIndicatorTest.BASE_URL,
      "sanmibuh.rest.tedee.api-key=" + TedeeBridgeHealthIndicatorTest.API_KEY,
      "sanmibuh.rest.tedee.callback-secret=callback-secret",
      "sanmibuh.rest.tedee.retry.max-retries=" + TedeeBridgeHealthIndicatorTest.MAX_RETRIES,
      "sanmibuh.rest.tedee.retry.initial-interval=1",
      "sanmibuh.rest.tedee.retry.multiplier=1",
      "sanmibuh.rest.tedee.retry.max-interval=1"
    })
@ExtendWith(SoftAssertionsExtension.class)
class TedeeBridgeHealthIndicatorTest {

  static final String BASE_URL = "http://localhost/v1.0";
  static final String API_KEY = "BE9xnPnGfVUS";
  static final int MAX_RETRIES = 2;
  private static final int EXPECTED_ATTEMPTS = MAX_RETRIES + 1;
  private static final long FIXED_MILLIS = 1691058833000L;
  private static final String EXPECTED_API_TOKEN =
      "e59d9763edc6e59f2faccf9a769e5cf170d68439c3fd67afae5e3e72d0463a711691058833000";
  private static final String BRIDGE_URL = BASE_URL + "/bridge";
  private static final String GET_DETAILS = "getDetails";

  @Autowired private TedeeBridgeHealthIndicator sut;

  @Autowired private MockRestServiceServer server;

  @Autowired private MeterRegistry meterRegistry;

  @MockitoBean private Clock clock;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @BeforeEach
  void clearMetrics() {
    meterRegistry.clear();
  }

  @Test
  void should_reportUpWithBridgeDetails_whenBridgeIsConnected() {
    given(clock.millis()).willReturn(FIXED_MILLIS);
    server
        .expect(requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andExpect(header("api_token", EXPECTED_API_TOKEN))
        .andRespond(
            withSuccess(
                """
                {
                  "name": "Bridge-8C14",
                  "isConnected": 1
                }
                """,
                MediaType.APPLICATION_JSON));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.UP);
    softly.then(health.getDetails()).containsEntry("name", "Bridge-8C14");
    softly.then(health.getDetails()).containsEntry("connected", true);
    thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, GET_DETAILS)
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
          "name": "Bridge-8C14",
          "isConnected": 0
        }
        """,
        """
        {
          "name": "Bridge-8C14"
        }
        """
      })
  void should_reportOutOfService_whenBridgeIsNotConnected(final String body) {
    server
        .expect(requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
    softly.then(health.getDetails()).containsEntry("name", "Bridge-8C14");
    softly.then(health.getDetails()).containsEntry("connected", false);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        """
        {
          "isConnected": 1
        }
        """,
        """
        {
          "name": null,
          "isConnected": 1
        }
        """,
        """
        {
          "name": "",
          "isConnected": 1
        }
        """,
        """
        {
          "name": "  ",
          "isConnected": 1
        }
        """
      })
  void should_omitName_whenBridgeReturnsNoUsableName(final String body) {
    server
        .expect(requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.UP);
    softly.then(health.getDetails()).containsEntry("connected", true);
    softly.then(health.getDetails()).doesNotContainKey("name");
  }

  static Stream<Arguments> transientBridgeErrors() {
    return Stream.of(
        Arguments.of(HttpStatus.METHOD_NOT_ALLOWED),
        Arguments.of(HttpStatus.NOT_ACCEPTABLE),
        Arguments.of(HttpStatus.CONFLICT),
        Arguments.of(HttpStatus.BAD_GATEWAY),
        Arguments.of(HttpStatus.SERVICE_UNAVAILABLE),
        Arguments.of(HttpStatus.GATEWAY_TIMEOUT));
  }

  static Stream<Arguments> permanentBridgeErrors() {
    return Stream.of(
        Arguments.of(HttpStatus.BAD_REQUEST),
        Arguments.of(HttpStatus.UNAUTHORIZED),
        Arguments.of(HttpStatus.FORBIDDEN),
        Arguments.of(HttpStatus.NOT_FOUND),
        Arguments.of(HttpStatus.INTERNAL_SERVER_ERROR));
  }

  @ParameterizedTest
  @MethodSource("transientBridgeErrors")
  void should_retryThenReportOutOfService_whenBridgeKeepsRespondingWithTransientError(
      final HttpStatus status) {
    server
        .expect(ExpectedCount.times(EXPECTED_ATTEMPTS), requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withStatus(status));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(BridgeTemporarilyUnavailableException.class.getName());
    thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, GET_DETAILS)
        .hasAttempts(EXPECTED_ATTEMPTS)
        .hasRetries(MAX_RETRIES)
        .hasSuccesses(0)
        .hasTransientFailures(EXPECTED_ATTEMPTS)
        .hasPermanentFailures(0);
  }

  @Test
  void should_retryThenReportOutOfService_whenBridgeIsUnreachable() {
    server
        .expect(ExpectedCount.times(EXPECTED_ATTEMPTS), requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withException(new IOException("bridge unreachable")));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(BridgeTemporarilyUnavailableException.class.getName());
    thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, GET_DETAILS)
        .hasAttempts(EXPECTED_ATTEMPTS)
        .hasRetries(MAX_RETRIES)
        .hasSuccesses(0)
        .hasTransientFailures(EXPECTED_ATTEMPTS)
        .hasPermanentFailures(0);
  }

  @Test
  void should_retryUntilUp_whenBridgeRespondsWithTransientErrorThenRecovers() {
    server
        .expect(requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
    server
        .expect(requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                """
                {
                  "name": "Bridge-8C14",
                  "isConnected": 1
                }
                """,
                MediaType.APPLICATION_JSON));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.UP);
    softly.then(health.getDetails()).containsEntry("connected", true);
    thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, GET_DETAILS)
        .hasAttempts(2)
        .hasRetries(1)
        .hasSuccesses(1)
        .hasTransientFailures(1)
        .hasPermanentFailures(0);
  }

  @ParameterizedTest
  @MethodSource("permanentBridgeErrors")
  void should_reportDownWithoutRetrying_whenBridgeRespondsWithPermanentError(
      final HttpStatus status) {
    server
        .expect(ExpectedCount.once(), requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withStatus(status));

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.DOWN);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(BridgeOperationFailedException.class.getName());
    thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, GET_DETAILS)
        .hasAttempts(1)
        .hasRetries(0)
        .hasSuccesses(0)
        .hasTransientFailures(0)
        .hasPermanentFailures(1);
  }

  @Test
  void should_reportDownWithoutRetrying_whenBridgeReturnsEmptyBody() {
    server
        .expect(ExpectedCount.once(), requestTo(BRIDGE_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withNoContent());

    final var health = sut.health();

    server.verify();
    softly.then(health.getStatus()).isEqualTo(Status.DOWN);
    softly
        .then(health.getDetails().get("error"))
        .asString()
        .contains(BridgeOperationFailedException.class.getName());
    thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, GET_DETAILS)
        .hasAttempts(1)
        .hasRetries(0)
        .hasSuccesses(0)
        .hasTransientFailures(0)
        .hasPermanentFailures(1);
  }
}
