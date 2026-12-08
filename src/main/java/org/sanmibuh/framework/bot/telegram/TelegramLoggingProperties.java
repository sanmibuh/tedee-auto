package org.sanmibuh.framework.bot.telegram;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.logging.LogLevel;

@ConfigurationProperties(prefix = "sanmibuh.logging.telegram")
public record TelegramLoggingProperties(LogLevel minLevel, long cooldown) {}
