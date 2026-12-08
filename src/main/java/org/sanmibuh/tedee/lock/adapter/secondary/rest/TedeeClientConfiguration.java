package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import com.tedee.bridge.client.ApiClient;
import com.tedee.bridge.client.api.LockApi;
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
public class TedeeClientConfiguration {

  @Bean
  LockGateway lockGateway(
      final RestClient.Builder builder,
      final TedeeProperties properties,
      final TedeeApiTokenInterceptor interceptor) {
    return new TedeeLockGateway(new LockApi(apiClient(builder, properties, interceptor)));
  }

  private ApiClient apiClient(
      final RestClient.Builder builder,
      final TedeeProperties properties,
      final TedeeApiTokenInterceptor interceptor) {
    final var apiClient = new ApiClient(builder.requestInterceptor(interceptor).build());
    apiClient.setBasePath(properties.baseUrl().toString());
    return apiClient;
  }
}
