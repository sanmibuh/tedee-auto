package org.sanmibuh.framework.notifier.telegram;

import org.sanmibuh.framework.resilience.ResilienceRuntimeHints;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.RestClient;

@AutoConfiguration
@EnableResilientMethods
@EnableConfigurationProperties({
  TelegramProperties.class,
  TelegramNotificationProperties.class,
  SummaryProperties.class
})
@ImportRuntimeHints({TelegramRuntimeHints.class, ResilienceRuntimeHints.class})
public class TelegramNotificationConfiguration {

  @Bean
  TelegramGateway telegramNotifier(
      final RestClient.Builder builder, final TelegramProperties properties) {
    return new TelegramNotifier(builder, properties);
  }
}
