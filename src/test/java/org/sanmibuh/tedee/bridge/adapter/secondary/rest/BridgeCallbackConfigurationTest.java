package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import static org.sanmibuh.framework.observability.IntegrationMetricsAssert.thenIntegrationMetrics;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.framework.observability.IntegrationMetricsConfiguration;
import org.sanmibuh.framework.resilience.RetryProperties;
import org.sanmibuh.tedee.rest.TedeeInfrastructureConfiguration;
import org.sanmibuh.tedee.rest.TedeeProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

@ExtendWith(SoftAssertionsExtension.class)
class BridgeCallbackConfigurationTest {

  private final ApplicationContextRunner sut =
      new ApplicationContextRunner()
          .withUserConfiguration(
              TedeeInfrastructureConfiguration.class,
              BridgeCallbackConfiguration.class,
              IntegrationMetricsConfiguration.class,
              TestConfiguration.class);

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private static void respond(final HttpExchange exchange, final int request) throws IOException {
    final var response =
        request == 1
            ? "[]"
            : """
            {"id": 1}
            """;
    exchange.getResponseHeaders().set("Content-Type", MediaType.APPLICATION_JSON_VALUE);
    exchange.sendResponseHeaders(200, response.length());
    exchange.getResponseBody().write(response.getBytes(StandardCharsets.UTF_8));
    exchange.close();
  }

  @Test
  @SneakyThrows
  void should_useSeparateConnections_whenQueryingAndMutatingCallbacks() {
    final var requests = new AtomicInteger();
    final Set<Integer> sourcePorts = ConcurrentHashMap.newKeySet();
    final var server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext(
        "/v1.0/callback",
        exchange -> {
          sourcePorts.add(exchange.getRemoteAddress().getPort());
          try {
            respond(exchange, requests.incrementAndGet());
          } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
          }
        });
    server.start();
    final var properties =
        new TedeeProperties(
            URI.create("http://localhost:" + server.getAddress().getPort() + "/v1.0"),
            "secret-token",
            "callback-secret",
            new RetryProperties(2, 500L, 2.0, 5000L));
    try {
      sut.withPropertyValues(
              "sanmibuh.rest.tedee.base-url=" + properties.baseUrl(),
              "sanmibuh.rest.tedee.api-key=" + properties.apiKey(),
              "sanmibuh.rest.tedee.callback-secret=" + properties.callbackSecret(),
              "sanmibuh.rest.tedee.retry.max-retries=2",
              "sanmibuh.rest.tedee.retry.initial-interval=500",
              "sanmibuh.rest.tedee.retry.multiplier=2.0",
              "sanmibuh.rest.tedee.retry.max-interval=5000")
          .run(context -> {
            context.getBean(CallbackQueryApi.class).getCallbacks();
            context
                .getBean(CallbackCommandApi.class)
                .createCallback(new com.tedee.bridge.client.model.CallbackDetailsNoId());

            final var meterRegistry = context.getBean(MeterRegistry.class);
            thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "getCallbacks")
                .hasAttempts(1)
                .hasRetries(0)
                .hasSuccesses(1)
                .hasTransientFailures(0)
                .hasPermanentFailures(0);
            thenIntegrationMetrics(meterRegistry, TedeeProperties.INTEGRATION, "createCallback")
                .hasAttempts(1)
                .hasRetries(0)
                .hasSuccesses(1)
                .hasTransientFailures(0)
                .hasPermanentFailures(0);
          });

      softly.then(requests.get()).isEqualTo(2);
      softly.then(sourcePorts).hasSize(2);
    } finally {
      server.stop(0);
    }
  }

  @Configuration
  static class TestConfiguration {

    @Bean
    Clock clock() {
      return Clock.systemUTC();
    }

    @Bean
    RestClient.Builder restClientBuilder() {
      return RestClient.builder();
    }
  }
}
