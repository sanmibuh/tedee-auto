package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.model.BridgeDetails.IsConnectedEnum;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.framework.health.IntegrationHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.util.StringUtils;

@RequiredArgsConstructor
final class TedeeBridgeHealthIndicator extends IntegrationHealthIndicator {

  private final BridgeGateway bridgeGateway;

  @Override
  protected Health check() {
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
