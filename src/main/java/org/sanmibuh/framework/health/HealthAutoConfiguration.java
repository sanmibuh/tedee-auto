package org.sanmibuh.framework.health;

import org.sanmibuh.framework.i18n.I18nAutoConfiguration;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointAutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = {HealthEndpointAutoConfiguration.class, I18nAutoConfiguration.class})
public class HealthAutoConfiguration {

  @Bean
  HealthTelegramCommand healthTelegramCommand(
      final HealthEndpoint healthEndpoint, final LocalizedMessages messages) {
    return new HealthTelegramCommand(healthEndpoint, messages);
  }
}
