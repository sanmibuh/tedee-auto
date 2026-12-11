package org.sanmibuh.tedee.bridge.adapter.secondary.rest;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.BDDMockito.given;

import com.tedee.bridge.client.api.CallbackApi;
import com.tedee.bridge.client.model.CallbackDetailsNoId;
import com.tedee.bridge.client.model.CallbackIDsingle;
import java.nio.charset.StandardCharsets;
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
class TedeeCallbackCommandApiTest {

  @Mock CallbackApi callbackApi;

  @InjectMocks TedeeCallbackCommandApi sut;

  @Test
  void should_returnCreatedCallback_whenCreatingCallback() {
    final var callback = new CallbackDetailsNoId();
    final var createdCallback = new CallbackIDsingle();
    given(callbackApi.postSingleCallback(callback)).willReturn(createdCallback);

    final var result = sut.createCallback(callback);

    then(result).isSameAs(createdCallback);
  }

  @Test
  void should_translateToTransientException_whenCreatingCallbackFailsTransiently() {
    final var callback = new CallbackDetailsNoId();
    given(callbackApi.postSingleCallback(callback))
        .willThrow(new ResourceAccessException("Bridge unreachable"));

    thenThrownBy(() -> sut.createCallback(callback))
        .isInstanceOf(BridgeTemporarilyUnavailableException.class);
  }

  @Test
  void should_translateToPermanentException_whenCreatingCallbackFailsPermanently() {
    final var callback = new CallbackDetailsNoId();
    given(callbackApi.postSingleCallback(callback))
        .willThrow(
            new RestClientResponseException(
                "Unauthorized",
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                HttpHeaders.EMPTY,
                new byte[0],
                StandardCharsets.UTF_8));

    thenThrownBy(() -> sut.createCallback(callback))
        .isInstanceOf(BridgeOperationFailedException.class);
  }
}
