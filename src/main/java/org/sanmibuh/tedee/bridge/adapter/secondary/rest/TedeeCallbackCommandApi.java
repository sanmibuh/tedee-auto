package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.api.CallbackApi;
import com.tedee.bridge.client.model.CallbackDetailsNoId;
import com.tedee.bridge.client.model.CallbackIDsingle;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeOperationFailedException;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeTemporarilyUnavailableException;
import org.sanmibuh.tedee.rest.TedeeRestExceptionTranslator;
import org.springframework.web.client.RestClientException;

@RequiredArgsConstructor
final class TedeeCallbackCommandApi implements CallbackCommandApi {

  private final CallbackApi callbackApi;

  @Override
  public CallbackIDsingle createCallback(final CallbackDetailsNoId callback) {
    try {
      return callbackApi.postSingleCallback(callback);
    } catch (final RestClientException exception) {
      throw TedeeRestExceptionTranslator.translate(
          exception,
          BridgeTemporarilyUnavailableException::new,
          BridgeOperationFailedException::new);
    }
  }
}
