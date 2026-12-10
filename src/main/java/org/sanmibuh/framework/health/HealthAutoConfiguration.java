package org.sanmibuh.framework.health;

import org.jspecify.annotations.Nullable;
import org.sanmibuh.framework.bot.telegram.TelegramBotConfiguration;
import org.sanmibuh.framework.i18n.I18nAutoConfiguration;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointAutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(
    after = {HealthEndpointAutoConfiguration.class, I18nAutoConfiguration.class},
    before = TelegramBotConfiguration.class)
public class HealthAutoConfiguration {

  @Bean
  @ConditionalOnBean({HealthEndpoint.class, LocalizedMessages.class})
  @Nullable HealthTelegramCommand healthTelegramCommand(
      final HealthEndpoint healthEndpoint, final LocalizedMessages messages) {
    return null;
  }
}
