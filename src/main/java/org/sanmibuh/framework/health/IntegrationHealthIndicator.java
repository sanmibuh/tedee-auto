package org.sanmibuh.framework.health;

import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.domain.TransientIntegrationException;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

public abstract class IntegrationHealthIndicator implements HealthIndicator {

  @Override
  public final Health health() {
    try {
      return check();
    } catch (final TransientIntegrationException exception) {
      return Health.outOfService().withException(exception).build();
    } catch (final IntegrationException exception) {
      return Health.down(exception).build();
    }
  }

  protected abstract Health check();
}
