package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.ApiClient;
import com.tedee.bridge.client.api.BridgeApi;
import org.sanmibuh.framework.resilience.ResilienceRuntimeHints;
import org.sanmibuh.tedee.rest.TedeeApiTokenInterceptor;
import org.sanmibuh.tedee.rest.TedeeProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.RestClient;

@Configuration
@EnableResilientMethods
@ImportRuntimeHints(ResilienceRuntimeHints.class)
public class TedeeBridgeHealthConfiguration {

  @Bean
  BridgeGateway bridgeGateway(
      final RestClient.Builder builder,
      final TedeeProperties properties,
      final TedeeApiTokenInterceptor interceptor) {
    final var apiClient = new ApiClient(builder.requestInterceptor(interceptor).build());
    apiClient.setBasePath(properties.baseUrl().toString());
    return new TedeeBridgeGateway(new BridgeApi(apiClient));
  }

  @Bean
  TedeeBridgeHealthIndicator tedeeBridgeHealthIndicator(final BridgeGateway bridgeGateway) {
    return new TedeeBridgeHealthIndicator(bridgeGateway);
  }
}
