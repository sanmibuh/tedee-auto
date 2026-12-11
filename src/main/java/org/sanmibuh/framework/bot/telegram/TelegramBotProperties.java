package org.sanmibuh.framework.bot.telegram;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.bot.telegram")
public record TelegramBotProperties(@Positive @DefaultValue("2000") long pollDelay) {}
