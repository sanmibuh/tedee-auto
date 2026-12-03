package org.sanmibuh.framework.bot.telegram;

import java.util.List;
import org.sanmibuh.ddd.adapter.DddAutoConfiguration;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.resilience.ResilienceRuntimeHints;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.RestClient;

@AutoConfiguration(after = DddAutoConfiguration.class)
@EnableResilientMethods
@EnableConfigurationProperties({TelegramProperties.class, TelegramBotProperties.class})
@ImportRuntimeHints({TelegramBotRuntimeHints.class, ResilienceRuntimeHints.class})
public class TelegramBotConfiguration {

  @Bean
  TelegramBotGateway telegramBotGateway(
      final RestClient.Builder builder, final TelegramProperties properties) {
    return new TelegramBotClient(builder, properties);
  }

  @Bean
  @ConditionalOnBean(CommandBus.class)
  TelegramBot telegramBot(
      final TelegramBotGateway gateway,
      final TelegramProperties properties,
      final CommandBus commandBus,
      final List<TelegramCommand> commands,
      final List<TelegramWizard> wizards) {
    return new TelegramBot(gateway, properties, commandBus, commands, wizards);
  }

  @Bean
  @ConditionalOnBean(TelegramBot.class)
  TelegramBotPoller telegramBotPoller(
      final TelegramBotGateway gateway, final TelegramBot telegramBot) {
    return new TelegramBotPoller(gateway, telegramBot);
  }
}
