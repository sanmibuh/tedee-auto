package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.api.BridgeApi;
import com.tedee.bridge.client.model.BridgeDetails;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeOperationFailedException;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeTemporarilyUnavailableException;
import org.sanmibuh.tedee.rest.TedeeRestExceptionTranslator;
import org.springframework.web.client.RestClientException;

@RequiredArgsConstructor
final class TedeeBridgeGateway implements BridgeGateway {

  private final BridgeApi bridgeApi;

  @Override
  public BridgeDetails getDetails() {
    try {
      final var details = bridgeApi.getBridgeDetails();
      if (details == null) {
        throw new BridgeOperationFailedException();
      }
      return details;
    } catch (final RestClientException exception) {
      throw TedeeRestExceptionTranslator.translate(
          exception,
          BridgeTemporarilyUnavailableException::new,
          BridgeOperationFailedException::new);
    }
  }
}
