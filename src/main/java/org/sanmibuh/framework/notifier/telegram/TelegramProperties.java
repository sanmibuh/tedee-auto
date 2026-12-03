package org.sanmibuh.framework.notifier.telegram;

import jakarta.validation.constraints.NotBlank;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sanmibuh.telegram")
public record TelegramProperties(
    @NotBlank String baseUrl,
    @NotBlank String botToken,
    @NotBlank String chatId,
    @Nullable String adminChatId) {

  public TelegramProperties {
    adminChatId = adminChatId == null || adminChatId.isBlank() ? chatId : adminChatId;
  }
}
