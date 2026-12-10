package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.api.BridgeApi;
import com.tedee.bridge.client.model.BridgeDetails;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeOperationFailedException;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeTemporarilyUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@RequiredArgsConstructor
final class TedeeBridgeGateway implements BridgeGateway {

  private final BridgeApi bridgeApi;

  @Override
  public BridgeDetails getDetails() {
    try {
      return bridgeApi.getBridgeDetails();
    } catch (final RestClientException exception) {
      throw translateException(exception);
    }
  }

  private RuntimeException translateException(final RestClientException exception) {
    return switch (exception) {
      case RestClientResponseException response -> translateResponse(response);
      default -> new BridgeTemporarilyUnavailableException(exception);
    };
  }

  private RuntimeException translateResponse(final RestClientResponseException exception) {
    return switch (HttpStatus.resolve(exception.getStatusCode().value())) {
      case METHOD_NOT_ALLOWED,
          NOT_ACCEPTABLE,
          CONFLICT,
          BAD_GATEWAY,
          SERVICE_UNAVAILABLE,
          GATEWAY_TIMEOUT ->
          new BridgeTemporarilyUnavailableException(exception);
      case null, default -> new BridgeOperationFailedException(exception);
    };
  }
}
