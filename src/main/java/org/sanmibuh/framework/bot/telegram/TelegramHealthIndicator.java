package org.sanmibuh.framework.bot.telegram;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

@RequiredArgsConstructor
public final class TelegramHealthIndicator implements HealthIndicator {

  private final TelegramBotGateway gateway;

  @Override
  public Health health() {
    throw new UnsupportedOperationException();
  }
}
