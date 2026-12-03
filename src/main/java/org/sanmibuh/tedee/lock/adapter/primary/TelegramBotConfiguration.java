package org.sanmibuh.tedee.lock.adapter.primary;

import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.resilience.ResilienceRuntimeHints;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.RestClient;

@Configuration
@EnableResilientMethods
@EnableConfigurationProperties({TelegramProperties.class, TelegramBotProperties.class})
@ImportRuntimeHints({TelegramBotRuntimeHints.class, ResilienceRuntimeHints.class})
public class TelegramBotConfiguration {

  @Bean
  TelegramBotGateway telegramBotGateway(
      final RestClient.Builder builder, final TelegramProperties properties) {
    return new TelegramBotClient(builder, properties);
  }
}
