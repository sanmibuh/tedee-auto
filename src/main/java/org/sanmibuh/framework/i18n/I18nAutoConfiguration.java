package org.sanmibuh.framework.i18n;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = MessageSourceAutoConfiguration.class)
@EnableConfigurationProperties(WebProperties.class)
public class I18nAutoConfiguration {

  @Bean
  LocalizedMessages localizedMessages(
      final MessageSource messages, final WebProperties webProperties) {
    return new LocalizedMessages(messages, webProperties);
  }
}
