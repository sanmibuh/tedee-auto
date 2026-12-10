package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Clock;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.tedee.rest.TedeeInfrastructureConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;

@RestClientTest
@Import({TedeeBridgeHealthConfiguration.class, TedeeInfrastructureConfiguration.class})
@TestPropertySource(
    properties = {
      "sanmibuh.rest.tedee.base-url=" + TedeeBridgeHealthIndicatorTest.BASE_URL,
      "sanmibuh.rest.tedee.api-key=" + TedeeBridgeHealthIndicatorTest.API_KEY,
      "sanmibuh.rest.tedee.callback-secret=callback-secret",
      "sanmibuh.rest.tedee.retry.max-retries=2",
      "sanmibuh.rest.tedee.retry.initial-interval=1",
      "sanmibuh.rest.tedee.retry.multiplier=1",
      "sanmibuh.rest.tedee.retry.max-interval=1"
    })
@ExtendWith(SoftAssertionsExtension.class)
class TedeeBridgeHealthIndicatorTest {

  static final String BASE_URL = "http://localhost/v1.0";
  static final String API_KEY = "BE9xnPnGfVUS";
  private static final long FIXED_MILLIS = 1691058833000L;
  private static final String EXPECTED_API_TOKEN =
      "e59d9763edc6e59f2faccf9a769e5cf170d68439c3fd67afae5e3e72d0463a711691058833000";
  private static final String BRIDGE_URL = BASE_URL + "/bridge";

  @Autowired private TedeeBridgeHealthIndicator sut;

  @Autowired private MockRestServiceServer server;

  @MockitoBean private Clock clock;

  @InjectSoftAssertions private BDDSoftAssertions softly;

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
}
