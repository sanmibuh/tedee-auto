package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import com.tedee.bridge.client.api.CallbackApi;
import com.tedee.bridge.client.model.CallbackDetails;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeOperationFailedException;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeTemporarilyUnavailableException;
import org.sanmibuh.tedee.rest.TedeeRestExceptionTranslator;
import org.springframework.web.client.RestClientException;

@RequiredArgsConstructor
final class TedeeCallbackQueryApi implements CallbackQueryApi {

  private final CallbackApi callbackApi;

  @Override
  public List<CallbackDetails> getCallbacks() {
    try {
      return callbackApi.getCallback();
    } catch (final RestClientException exception) {
      throw TedeeRestExceptionTranslator.translate(
          exception,
          BridgeTemporarilyUnavailableException::new,
          BridgeOperationFailedException::new);
    }
  }
}
