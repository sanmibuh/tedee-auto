package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.BDDMockito.given;

import com.tedee.bridge.client.api.CallbackApi;
import com.tedee.bridge.client.model.CallbackDetails;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeOperationFailedException;
import org.sanmibuh.tedee.bridge.domain.exception.BridgeTemporarilyUnavailableException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

@ExtendWith(MockitoExtension.class)
class TedeeCallbackQueryApiTest {

  @Mock CallbackApi callbackApi;

  @InjectMocks TedeeCallbackQueryApi sut;

  @Test
  void should_returnCallbacks_whenRetrievingCallbacks() {
    final var callbacks = List.of(new CallbackDetails());
    given(callbackApi.getCallback()).willReturn(callbacks);

    final var result = sut.getCallbacks();

    then(result).isSameAs(callbacks);
  }

  @Test
  void should_translateToTransientException_whenRetrievingCallbacksFailsTransiently() {
    given(callbackApi.getCallback()).willThrow(new ResourceAccessException("Bridge unreachable"));

    thenThrownBy(sut::getCallbacks).isInstanceOf(BridgeTemporarilyUnavailableException.class);
  }

  @Test
  void should_translateToPermanentException_whenRetrievingCallbacksFailsPermanently() {
    given(callbackApi.getCallback())
        .willThrow(
            new RestClientResponseException(
                "Unauthorized",
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                HttpHeaders.EMPTY,
                new byte[0],
                StandardCharsets.UTF_8));

    thenThrownBy(sut::getCallbacks).isInstanceOf(BridgeOperationFailedException.class);
  }
}
