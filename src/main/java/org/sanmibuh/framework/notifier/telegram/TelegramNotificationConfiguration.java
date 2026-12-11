package org.sanmibuh.framework.notifier.telegram;

import org.sanmibuh.framework.bot.telegram.TelegramBotConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ImportRuntimeHints;

@AutoConfiguration(after = TelegramBotConfiguration.class)
@EnableConfigurationProperties({TelegramProperties.class, SummaryProperties.class})
@ImportRuntimeHints(TelegramRuntimeHints.class)
public class TelegramNotificationConfiguration {}
