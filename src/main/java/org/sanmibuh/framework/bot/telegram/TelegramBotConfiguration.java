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
      final TelegramMessageDispatcher dispatcher) {
    return new DeviceDisconnectionAlertManager(taskScheduler, clock, properties, dispatcher);
  }

  @Bean
  TelegramMessageDispatcher telegramMessageDispatcher(final TelegramGateway gateway) {
    return new TelegramMessageDispatcher(gateway);
  }

  @Bean
  TelegramLogAppender telegramLogAppender(
      final TelegramMessageDispatcher dispatcher,
      final TelegramLoggingProperties properties,
      final Clock clock) {
    return new TelegramLogAppender(dispatcher, properties, clock);
  }

  @Bean
  TelegramGateway telegramGateway(
      final RestClient.Builder builder, final TelegramProperties properties) {
    return new TelegramClient(builder, properties);
  }

  @Bean
  TelegramBot telegramBot(
      final TelegramGateway gateway,
      final TelegramMessageDispatcher dispatcher,
      final TelegramProperties properties,
      final CommandBus commandBus,
      final LocalizedMessages messages,
      final List<TelegramCommand> commands,
      final List<TelegramWizard> wizards) {
    return new TelegramBot(
        gateway, dispatcher, properties, commandBus, messages, commands, wizards);
  }

  @Bean
  TelegramBotPoller telegramBotPoller(
      final TelegramGateway gateway, final TelegramBot telegramBot) {
    return new TelegramBotPoller(gateway, telegramBot);
  }

  @Bean
  TelegramBotCommandRegistrar telegramBotCommandRegistrar(
      final TelegramGateway gateway, final List<TelegramCommand> commands) {
    return new TelegramBotCommandRegistrar(gateway, commands);
  }

  @Bean
  TelegramHealthIndicator telegramHealthIndicator(final TelegramGateway gateway) {
    return new TelegramHealthIndicator(gateway);
  }

  @Bean
  TelegramLifecycleNotifier telegramLifecycleNotifier(
      final TelegramMessageDispatcher dispatcher, final LocalizedMessages messages) {
    return new TelegramLifecycleNotifier(dispatcher, messages);
  }
}
