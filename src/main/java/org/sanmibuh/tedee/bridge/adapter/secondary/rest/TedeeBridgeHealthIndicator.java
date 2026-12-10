package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

@RequiredArgsConstructor
final class TedeeBridgeHealthIndicator implements HealthIndicator {

  private final BridgeGateway bridgeGateway;

  @Override
  public Health health() {
    throw new UnsupportedOperationException();
  }
}
