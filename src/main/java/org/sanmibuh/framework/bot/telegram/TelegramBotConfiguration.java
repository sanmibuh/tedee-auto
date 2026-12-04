package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import java.util.Locale;
import org.sanmibuh.ddd.adapter.DddAutoConfiguration;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.resilience.ResilienceRuntimeHints;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.RestClient;

@AutoConfiguration(after = DddAutoConfiguration.class)
@EnableResilientMethods
@EnableConfigurationProperties({
  TelegramProperties.class,
  TelegramBotProperties.class,
  WebProperties.class
})
@ImportRuntimeHints({TelegramBotRuntimeHints.class, ResilienceRuntimeHints.class})
public class TelegramBotConfiguration {

  @Bean
  TelegramBotGateway telegramBotGateway(
      final RestClient.Builder builder, final TelegramProperties properties) {
    return new TelegramBotClient(builder, properties);
  }

  @Bean
  TelegramBot telegramBot(
      final TelegramBotGateway gateway,
      final TelegramProperties properties,
      final CommandBus commandBus,
      final MessageSource messages,
      final WebProperties webProperties,
      final List<TelegramCommand> commands,
      final List<TelegramWizard> wizards) {
    return new TelegramBot(
        gateway,
        properties,
        commandBus,
        messages,
        () -> resolveLocale(webProperties),
        commands,
        wizards);
  }

  @Bean
  TelegramBotPoller telegramBotPoller(
      final TelegramBotGateway gateway, final TelegramBot telegramBot) {
    return new TelegramBotPoller(gateway, telegramBot);
  }

  static Locale resolveLocale(final WebProperties webProperties) {
    final var locale = webProperties.getLocale();
    return locale == null ? Locale.ENGLISH : locale;
  }
}
