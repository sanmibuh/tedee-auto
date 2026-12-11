package org.sanmibuh.framework.bot.telegram;

import java.time.Clock;
import java.util.List;
import org.sanmibuh.ddd.adapter.DddAutoConfiguration;
import org.sanmibuh.ddd.port.CommandBus;
import org.sanmibuh.framework.i18n.I18nAutoConfiguration;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.telegram.TelegramProperties;
import org.sanmibuh.framework.resilience.ResilienceRuntimeHints;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.client.RestClient;

@AutoConfiguration(after = {DddAutoConfiguration.class, I18nAutoConfiguration.class})
@EnableResilientMethods
@EnableConfigurationProperties({
  TelegramProperties.class,
  TelegramBotProperties.class,
  TelegramLoggingProperties.class,
  DisconnectionProperties.class
})
@ImportRuntimeHints({TelegramBotRuntimeHints.class, ResilienceRuntimeHints.class})
public class TelegramBotConfiguration {

  @Bean
  DeviceDisconnectionAlertManager deviceDisconnectionAlertManager(
      final TaskScheduler taskScheduler,
      final Clock clock,
      final DisconnectionProperties properties,
      final TelegramBotGateway gateway) {
    return new DeviceDisconnectionAlertManager(taskScheduler, clock, properties, gateway);
  }

  @Bean
  TelegramLogAppender telegramLogAppender(
      final TelegramBotGateway gateway,
      final TelegramLoggingProperties properties,
      final Clock clock) {
    return new TelegramLogAppender(gateway, properties, clock);
  }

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
      final LocalizedMessages messages,
      final List<TelegramCommand> commands,
      final List<TelegramWizard> wizards) {
    return new TelegramBot(gateway, properties, commandBus, messages, commands, wizards);
  }

  @Bean
  TelegramBotPoller telegramBotPoller(
      final TelegramBotGateway gateway, final TelegramBot telegramBot) {
    return new TelegramBotPoller(gateway, telegramBot);
  }

  @Bean
  TelegramBotCommandRegistrar telegramBotCommandRegistrar(
      final TelegramBotGateway gateway, final List<TelegramCommand> commands) {
    return new TelegramBotCommandRegistrar(gateway, commands);
  }

  @Bean
  TelegramHealthIndicator telegramHealthIndicator(final TelegramBotGateway gateway) {
    return new TelegramHealthIndicator(gateway);
  }

  @Bean
  TelegramLifecycleNotifier telegramLifecycleNotifier(
      final TelegramBotGateway gateway, final LocalizedMessages messages) {
    return new TelegramLifecycleNotifier(gateway, messages);
  }
}
