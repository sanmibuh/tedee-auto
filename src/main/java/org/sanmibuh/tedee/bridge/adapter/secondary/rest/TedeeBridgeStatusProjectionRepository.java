package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjection;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjectionRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public final class TedeeBridgeStatusProjectionRepository
    implements BridgeStatusProjectionRepository {

  private final BridgeGateway bridgeGateway;

  @Override
  public BridgeStatusProjection get() {
    return new BridgeStatusProjection(Optional.empty());
  }
}
