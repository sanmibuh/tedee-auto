package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.model.BridgeDetails.IsConnectedEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.util.StringUtils;

@RequiredArgsConstructor
final class TedeeBridgeHealthIndicator implements HealthIndicator {

  private final BridgeGateway bridgeGateway;

  @Override
  public Health health() {
    final var details = bridgeGateway.getDetails();
    final var connected = details.getIsConnected() == IsConnectedEnum.NUMBER_1;
    final var builder =
        (connected ? Health.up() : Health.outOfService()).withDetail("connected", connected);
    if (StringUtils.hasText(details.getName())) {
      builder.withDetail("name", details.getName());
    }
    return builder.build();
  }
}
