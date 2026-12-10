package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.health.IntegrationHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.util.StringUtils;

@RequiredArgsConstructor
public final class TelegramHealthIndicator extends IntegrationHealthIndicator {

  private final TelegramBotGateway gateway;

  @Override
  protected Health check() {
    final var profile = gateway.getMe();
    final var builder = Health.up();
    if (StringUtils.hasText(profile.username())) {
      builder.withDetail("username", profile.username());
    }
    return builder.build();
  }
}
