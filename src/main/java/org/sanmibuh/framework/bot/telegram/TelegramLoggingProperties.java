package org.sanmibuh.framework.bot.telegram;

import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.logging.LogLevel;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.logging.telegram")
public record TelegramLoggingProperties(
    @DefaultValue("WARN") LogLevel minLevel,
    @DurationMin(nanos = 1) @DefaultValue("60s") Duration cooldown) {}
