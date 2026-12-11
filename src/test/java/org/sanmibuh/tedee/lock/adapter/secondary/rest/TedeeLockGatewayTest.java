package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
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
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.ddd.domain.AggregateNotFoundException;
import org.sanmibuh.framework.observability.IntegrationMetricsConfiguration;
import org.sanmibuh.tedee.lock.domain.exception.LockOperationFailedException;
import org.sanmibuh.tedee.lock.domain.exception.LockTemporarilyUnavailableException;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockState;
import org.sanmibuh.tedee.rest.TedeeInfrastructureConfiguration;
import org.sanmibuh.tedee.rest.TedeeProperties;
import org.springframework.beans.factory.annotation.Autowired;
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
  TedeeClientConfiguration.class,
  TedeeInfrastructureConfiguration.class,
  IntegrationMetricsConfiguration.class
})
@TestPropertySource(
    properties = {
      "sanmibuh.rest.tedee.base-url=" + TedeeLockGatewayTest.BASE_URL,
      "sanmibuh.rest.tedee.api-key=" + TedeeLockGatewayTest.API_KEY,
      "sanmibuh.rest.tedee.callback-secret=callback-secret",
      "sanmibuh.rest.tedee.retry.max-retries=" + TedeeLockGatewayTest.MAX_RETRIES,
      "sanmibuh.rest.tedee.retry.initial-interval=1",
      "sanmibuh.rest.tedee.retry.multiplier=1",
      "sanmibuh.rest.tedee.retry.max-interval=1"
    })
class TedeeLockGatewayTest {

  static final String BASE_URL = "http://localhost/v1.0";
  static final String API_KEY = "BE9xnPnGfVUS";
  static final int MAX_RETRIES = 2;
  private static final int EXPECTED_ATTEMPTS = MAX_RETRIES + 1;
  private static final long FIXED_MILLIS = 1691058833000L;
  private static final String EXPECTED_API_TOKEN =
      "e59d9763edc6e59f2faccf9a769e5cf170d68439c3fd67afae5e3e72d0463a711691058833000";
  private static final int DEVICE_ID = 42;
  private static final String LOCKS_URL = BASE_URL + "/lock";
  private static final String LOCK_DETAILS_URL = LOCKS_URL + "/" + DEVICE_ID;
  private static final String LOCK_URL = LOCK_DETAILS_URL + "/lock";

  @Autowired private LockGateway sut;

  @Autowired private MockRestServiceServer server;

  @Autowired private MeterRegistry meterRegistry;

  @MockitoBean private Clock clock;

  @BeforeEach
  void clearMetrics() {
    meterRegistry.clear();
  }

  @Nested
  class Locking {

    static Stream<Arguments> nonTransientBridgeErrors() {
      return Stream.of(
          Arguments.of(HttpStatus.NOT_FOUND, AggregateNotFoundException.class),
          Arguments.of(HttpStatus.UNAUTHORIZED, LockOperationFailedException.class),
          Arguments.of(HttpStatus.BAD_REQUEST, LockOperationFailedException.class),
          Arguments.of(HttpStatus.INTERNAL_SERVER_ERROR, LockOperationFailedException.class));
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

    @Test
    void should_postToLockEndpoint_whenLocking() {
      server
          .expect(requestTo(LOCK_URL))
          .andExpect(method(HttpMethod.POST))
          .andRespond(withNoContent());

      sut.lock(new LockId(DEVICE_ID));

      server.verify();
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "lock")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }

    @Test
    void should_sendApiToken_whenLocking() {
      given(clock.millis()).willReturn(FIXED_MILLIS);
      server
          .expect(requestTo(LOCK_URL))
          .andExpect(header("api_token", EXPECTED_API_TOKEN))
          .andRespond(withNoContent());

      sut.lock(new LockId(DEVICE_ID));

      server.verify();
    }

    @ParameterizedTest
    @MethodSource("nonTransientBridgeErrors")
    void should_translateWithoutRetrying_whenBridgeRespondsWithNonTransientError(
        final HttpStatus status, final Class<? extends Throwable> expectedException) {
      server
          .expect(ExpectedCount.once(), requestTo(LOCK_URL))
          .andExpect(method(HttpMethod.POST))
          .andRespond(withStatus(status));

      thenThrownBy(() -> sut.lock(new LockId(DEVICE_ID))).isInstanceOf(expectedException);

      server.verify();
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "lock")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(0)
          .hasTransientFailures(0)
          .hasPermanentFailures(1);
    }

    @ParameterizedTest
    @MethodSource("transientBridgeErrors")
    void should_retryUpToConfiguredAttemptsThenGiveUp_whenBridgeKeepsRespondingWithTransientError(
        final HttpStatus status) {
      server
          .expect(ExpectedCount.times(EXPECTED_ATTEMPTS), requestTo(LOCK_URL))
          .andExpect(method(HttpMethod.POST))
          .andRespond(withStatus(status));

      thenThrownBy(() -> sut.lock(new LockId(DEVICE_ID)))
          .isInstanceOf(LockTemporarilyUnavailableException.class);

      server.verify();
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "lock")
          .hasAttempts(EXPECTED_ATTEMPTS)
          .hasRetries(MAX_RETRIES)
          .hasSuccesses(0)
          .hasTransientFailures(EXPECTED_ATTEMPTS)
          .hasPermanentFailures(0);
    }

    @Test
    void should_retryThenGiveUp_whenBridgeIsUnreachable() {
      server
          .expect(ExpectedCount.times(EXPECTED_ATTEMPTS), requestTo(LOCK_URL))
          .andExpect(method(HttpMethod.POST))
          .andRespond(withException(new IOException("bridge unreachable")));

      thenThrownBy(() -> sut.lock(new LockId(DEVICE_ID)))
          .isInstanceOf(LockTemporarilyUnavailableException.class);

      server.verify();
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "lock")
          .hasAttempts(EXPECTED_ATTEMPTS)
          .hasRetries(MAX_RETRIES)
          .hasSuccesses(0)
          .hasTransientFailures(EXPECTED_ATTEMPTS)
          .hasPermanentFailures(0);
    }

    @Test
    void should_retryUntilSuccess_whenBridgeRespondsWithTransientErrorThenSucceeds() {
      server
          .expect(requestTo(LOCK_URL))
          .andExpect(method(HttpMethod.POST))
          .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
      server
          .expect(requestTo(LOCK_URL))
          .andExpect(method(HttpMethod.POST))
          .andRespond(withNoContent());

      sut.lock(new LockId(DEVICE_ID));

      server.verify();
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "lock")
          .hasAttempts(2)
          .hasRetries(1)
          .hasSuccesses(1)
          .hasTransientFailures(1)
          .hasPermanentFailures(0);
    }
  }

  @Nested
  class GettingLock {

    @Test
    void should_returnLockView_whenGettingLock() {
      server
          .expect(requestTo(LOCK_DETAILS_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  {
                    "id": %d,
                    "name": "Front door",
                    "state": 6,
                    "isConnected": 1,
                    "batteryLevel": 100
                  }
                  """
                      .formatted(DEVICE_ID),
                  MediaType.APPLICATION_JSON));

      final var lock = sut.get(new LockId(DEVICE_ID));

      server.verify();
      then(lock)
          .isEqualTo(
              ImmutableLockView.builder()
                  .id(DEVICE_ID)
                  .name("Front door")
                  .state(LockState.CLOSED)
                  .connected(true)
                  .batteryLevel(100)
                  .build());
    }

    @Test
    void should_returnDisconnectedLockView_whenBridgeReportsDisconnectedLock() {
      server
          .expect(requestTo(LOCK_DETAILS_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  {
                    "id": %d,
                    "name": "Front door",
                    "state": 6,
                    "isConnected": 0,
                    "batteryLevel": 0
                  }
                  """
                      .formatted(DEVICE_ID),
                  MediaType.APPLICATION_JSON));

      final var lock = sut.get(new LockId(DEVICE_ID));

      server.verify();
      then(lock)
          .isEqualTo(
              ImmutableLockView.builder()
                  .id(DEVICE_ID)
                  .name("Front door")
                  .state(LockState.CLOSED)
                  .connected(false)
                  .batteryLevel(0)
                  .build());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 101, 255})
    void should_returnNullBatteryLevel_whenBridgeReportsUnknownOrOutOfRangeBatteryLevel(
        final int batteryLevel) {
      server
          .expect(requestTo(LOCK_DETAILS_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  {
                    "id": %d,
                    "name": "Front door",
                    "state": 6,
                    "isConnected": 1,
                    "batteryLevel": %d
                  }
                  """
                      .formatted(DEVICE_ID, batteryLevel),
                  MediaType.APPLICATION_JSON));

      final var lock = sut.get(new LockId(DEVICE_ID));

      server.verify();
      then(lock)
          .isEqualTo(
              ImmutableLockView.builder()
                  .id(DEVICE_ID)
                  .name("Front door")
                  .state(LockState.CLOSED)
                  .connected(true)
                  .build());
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "get")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }

    @ParameterizedTest
    @MethodSource("stateForBridgeCode")
    void should_returnBridgeState_whenGettingLock(final int bridgeState, final LockState expected) {
      server
          .expect(requestTo(LOCK_DETAILS_URL))
          .andRespond(
              withSuccess(
                  """
                  {
                    "id": 42,
                    "name": "Front door",
                    "state": %d
                  }
                  """
                      .formatted(bridgeState),
                  MediaType.APPLICATION_JSON));

      then(sut.get(new LockId(DEVICE_ID)).state()).isEqualTo(expected);
    }

    static Stream<Arguments> stateForBridgeCode() {
      return Stream.of(
          Arguments.of(0, LockState.UNCALIBRATED),
          Arguments.of(1, LockState.CALIBRATION),
          Arguments.of(2, LockState.OPEN),
          Arguments.of(3, LockState.PARTIALLY_OPEN),
          Arguments.of(4, LockState.OPENING),
          Arguments.of(5, LockState.CLOSING),
          Arguments.of(6, LockState.CLOSED),
          Arguments.of(7, LockState.PULL_SPRING),
          Arguments.of(8, LockState.PULLING),
          Arguments.of(9, LockState.UNKNOWN),
          Arguments.of(255, LockState.UNPULLING));
    }

    @Test
    void should_throwNotFound_whenBridgeDoesNotKnowTheLock() {
      server
          .expect(ExpectedCount.once(), requestTo(LOCK_DETAILS_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(withStatus(HttpStatus.NOT_FOUND));

      thenThrownBy(() -> sut.get(new LockId(DEVICE_ID)))
          .isInstanceOf(AggregateNotFoundException.class);

      server.verify();
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "get")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(0)
          .hasTransientFailures(0)
          .hasPermanentFailures(1);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
          """
          {"id": 42}
          """,
          """
          {
            "id": 42,
            "name": null
          }
          """,
          """
          {
            "id": 42,
            "name": ""
          }
          """,
          """
          {
            "id": 42,
            "name": "  "
          }
          """
        })
    void should_returnDeviceIdAsName_whenBridgeReturnsNoUsableName(final String body) {
      server
          .expect(requestTo(LOCK_DETAILS_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

      final var lock = sut.get(new LockId(DEVICE_ID));

      then(lock)
          .isEqualTo(
              ImmutableLockView.builder()
                  .id(DEVICE_ID)
                  .name(String.valueOf(DEVICE_ID))
                  .state(LockState.UNKNOWN)
                  .build());
    }
  }

  @Nested
  class FindingAllLocks {

    @Test
    void should_returnLockViews_whenFindingAllLocks() {
      server
          .expect(requestTo(LOCKS_URL))
          .andExpect(method(HttpMethod.GET))
          .andRespond(
              withSuccess(
                  """
                  [
                    {
                      "id": 42,
                      "name": "Front door",
                      "state": 6
                    },
                    {
                      "id": 7,
                      "name": "Back door",
                      "state": 2
                    }
                  ]
                  """,
                  MediaType.APPLICATION_JSON));

      final var locks = sut.findAll();

      server.verify();
      then(locks)
          .isEqualTo(
              List.of(
                  ImmutableLockView.builder()
                      .id(42)
                      .name("Front door")
                      .state(LockState.CLOSED)
                      .build(),
                  ImmutableLockView.builder()
                      .id(7)
                      .name("Back door")
                      .state(LockState.OPEN)
                      .build()));
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "findAll")
          .hasAttempts(1)
          .hasRetries(0)
          .hasSuccesses(1)
          .hasTransientFailures(0)
          .hasPermanentFailures(0);
    }
  }

  @Nested
  class EveryOperation {

    @ParameterizedTest
    @EnumSource(Operation.class)
    void should_retryThenGiveUp_whenOperationKeepsFailingTransiently(final Operation operation) {
      server
          .expect(ExpectedCount.times(EXPECTED_ATTEMPTS), requestTo(operation.url))
          .andExpect(method(operation.method))
          .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

      thenThrownBy(() -> operation.call.accept(sut))
          .isInstanceOf(LockTemporarilyUnavailableException.class);

      server.verify();
      thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, operation.metricOperation)
          .hasAttempts(EXPECTED_ATTEMPTS)
          .hasRetries(MAX_RETRIES)
          .hasSuccesses(0)
          .hasTransientFailures(EXPECTED_ATTEMPTS)
          .hasPermanentFailures(0);
    }
  }

  @RequiredArgsConstructor
  enum Operation {
    LOCK("lock", HttpMethod.POST, TedeeLockGatewayTest.LOCK_URL, gateway -> gateway.lock(lockId())),
    GET(
        "get",
        HttpMethod.GET,
        TedeeLockGatewayTest.LOCK_DETAILS_URL,
        gateway -> gateway.get(lockId())),
    FIND_ALL("findAll", HttpMethod.GET, TedeeLockGatewayTest.LOCKS_URL, LockGateway::findAll);

    private final String metricOperation;
    private final HttpMethod method;
    private final String url;
    private final Consumer<LockGateway> call;

    private static LockId lockId() {
      return new LockId(DEVICE_ID);
    }
  }
}
