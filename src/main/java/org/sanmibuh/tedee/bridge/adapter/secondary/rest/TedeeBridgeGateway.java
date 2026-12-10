package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.api.BridgeApi;
import com.tedee.bridge.client.model.BridgeDetails;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class TedeeBridgeGateway implements BridgeGateway {

  private final BridgeApi bridgeApi;

  @Override
  public BridgeDetails getDetails() {
    throw new UnsupportedOperationException();
  }
}
