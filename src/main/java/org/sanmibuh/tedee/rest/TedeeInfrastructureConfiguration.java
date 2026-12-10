package org.sanmibuh.tedee.rest;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

@Configuration
@EnableConfigurationProperties(TedeeProperties.class)
@ImportRuntimeHints(TedeeReflectionHints.class)
public class TedeeInfrastructureConfiguration {

  public static final String TEDEE_INTEGRATION = "tedee";
  public static final String EVENTS_PATH = "/tedee/events";
  public static final String CALLBACK_SECRET_HEADER = "X-Tedee-Callback-Secret";

  @Bean
  TedeeApiTokenInterceptor tedeeApiTokenInterceptor(
      final TedeeProperties properties, final Clock clock) {
    return new TedeeApiTokenInterceptor(new TedeeApiTokenGenerator(properties.apiKey()), clock);
  }
}
