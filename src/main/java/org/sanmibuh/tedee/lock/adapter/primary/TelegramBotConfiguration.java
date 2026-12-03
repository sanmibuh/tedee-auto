package org.sanmibuh.tedee.lock.adapter.primary;

import org.sanmibuh.framework.resilience.ResilienceRuntimeHints;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.RestClient;

@Configuration
@EnableResilientMethods
@EnableConfigurationProperties(TelegramBotProperties.class)
@ImportRuntimeHints(ResilienceRuntimeHints.class)
public class TelegramBotConfiguration {

  @Bean
  TelegramBotGateway telegramBotGateway(
      final RestClient.Builder builder, final TelegramBotProperties properties) {
    return new TelegramBotClient(builder, properties);
  }
}
