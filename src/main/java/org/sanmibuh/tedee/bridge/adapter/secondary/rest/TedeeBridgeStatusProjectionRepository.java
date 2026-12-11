package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.model.BridgeDetails.IsConnectedEnum;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjection;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjectionRepository;
import org.sanmibuh.tedee.bridge.projection.status.ImmutableBridgeStatusProjection;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public final class TedeeBridgeStatusProjectionRepository
    implements BridgeStatusProjectionRepository {

  private final BridgeGateway bridgeGateway;

  @Override
  public BridgeStatusProjection get() {
    final var isConnected = bridgeGateway.getDetails().getIsConnected();
    return ImmutableBridgeStatusProjection.builder()
        .connected(Optional.ofNullable(isConnected).map(IsConnectedEnum.NUMBER_1::equals))
        .build();
  }
}
