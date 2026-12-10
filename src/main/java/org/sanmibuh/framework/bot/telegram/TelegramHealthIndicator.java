package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.util.StringUtils;

@RequiredArgsConstructor
public final class TelegramHealthIndicator implements HealthIndicator {

  private final TelegramBotGateway gateway;

  @Override
  public Health health() {
    try {
      final var profile = gateway.getMe();
      final var builder = Health.up();
      if (StringUtils.hasText(profile.username())) {
        builder.withDetail("username", profile.username());
      }
      return builder.build();
    } catch (final TransientIntegrationException exception) {
      return Health.outOfService().withException(exception).build();
    } catch (final IntegrationException exception) {
      return Health.down(exception).build();
    }
  }
}
