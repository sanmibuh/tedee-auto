package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;

import java.net.URI;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.resilience.RetryProperties;
import org.sanmibuh.tedee.rest.TedeeApiTokenGenerator;
import org.sanmibuh.tedee.rest.TedeeApiTokenInterceptor;
import org.sanmibuh.tedee.rest.TedeeProperties;
import org.springframework.web.client.RestClient;

class TedeeBridgeHealthConfigurationTest {

  private final TedeeBridgeHealthConfiguration sut = new TedeeBridgeHealthConfiguration();

  @Test
  void should_createBridgeGateway_whenConfigured() {
    final var gateway =
        sut.bridgeGateway(
            RestClient.builder(),
            new TedeeProperties(
                URI.create("http://bridge.local/v1.0"),
                "api-key",
                "callback-secret",
                new RetryProperties(2, 500L, 2.0, 5000L)),
            new TedeeApiTokenInterceptor(new TedeeApiTokenGenerator("api-key"), Clock.systemUTC()));

    then(gateway).isInstanceOf(TedeeBridgeGateway.class);
  }

  @Test
  void should_createTedeeBridgeHealthIndicator_whenConfigured() {
    final var indicator = sut.tedeeBridgeHealthIndicator(mock(BridgeGateway.class));

    then(indicator).isNotNull();
  }
}
