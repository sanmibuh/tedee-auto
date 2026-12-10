package org.sanmibuh.tedee.bridge.application;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjection;
import org.sanmibuh.tedee.bridge.projection.status.BridgeStatusProjectionRepository;

@RequiredArgsConstructor
public final class GetBridgeStatusHandler
    implements QueryHandler<GetBridgeStatusQuery, BridgeStatusProjection> {

  private final BridgeStatusProjectionRepository repository;

  @Override
  public BridgeStatusProjection handle(final GetBridgeStatusQuery query) {
    return new BridgeStatusProjection(Optional.empty());
  }
}
