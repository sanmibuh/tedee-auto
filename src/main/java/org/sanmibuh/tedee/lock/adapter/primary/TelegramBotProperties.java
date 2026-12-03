package org.sanmibuh.tedee.lock.adapter.primary;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.framework.resilience.RetryProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.bot.telegram")
public record TelegramBotProperties(
    @NotBlank String baseUrl,
    @NotBlank String botToken,
    @NotBlank String chatId,
    @Nullable String adminChatId,
    @Positive @DefaultValue("2000") long pollDelay,
    @Valid @NotNull RetryProperties retry) {

  public TelegramBotProperties {
    adminChatId = adminChatId == null || adminChatId.isBlank() ? chatId : adminChatId;
  }
}
