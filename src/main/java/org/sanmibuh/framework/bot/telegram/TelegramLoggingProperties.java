package org.sanmibuh.framework.bot.telegram;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.logging.LogLevel;

@ConfigurationProperties(prefix = "sanmibuh.logging.telegram")
public record TelegramLoggingProperties(
    @DefaultValue("WARN") LogLevel minLevel, @DefaultValue("60s") Duration cooldown) {}
