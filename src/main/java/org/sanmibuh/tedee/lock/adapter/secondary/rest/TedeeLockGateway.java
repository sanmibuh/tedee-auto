package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import com.tedee.bridge.client.api.LockApi;
import com.tedee.bridge.client.model.LockDetails;
import com.tedee.bridge.client.model.LockDetails.StateEnum;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.AggregateNotFoundException;
import org.sanmibuh.tedee.lock.domain.exception.LockOperationFailedException;
import org.sanmibuh.tedee.lock.domain.exception.LockTemporarilyUnavailableException;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.domain.vo.LockState;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@RequiredArgsConstructor
final class TedeeLockGateway implements LockGateway {

  private final LockApi lockApi;

  @Override
  public void lock(final LockId lockId) {
    final var deviceId = lockId.value();
    try {
      lockApi.postLock(deviceId);
    } catch (final RestClientException exception) {
      throw translateException(exception, deviceId);
    }
  }

  @Override
  public LockView get(final LockId lockId) {
    final var deviceId = lockId.value();
    try {
      final var details = lockApi.getLockById(deviceId);
      return toView(deviceId, details);
    } catch (final RestClientException exception) {
      throw translateException(exception, deviceId);
    }
  }

  @Override
  public List<LockView> findAll() {
    return lockApi.getLockList().stream()
        .map(details -> toView(Objects.requireNonNull(details.getId()), details))
        .toList();
  }

  private LockView toView(final int deviceId, final LockDetails details) {
    return new LockView(
        deviceId,
        StringUtils.hasText(details.getName()) ? details.getName() : String.valueOf(deviceId),
        toState(details.getState()));
  }

  private LockState toState(@Nullable final StateEnum bridgeState) {
    return bridgeState == null
        ? LockState.UNKNOWN
        : LockState.fromBridgeCode(bridgeState.getValue());
  }

  private RuntimeException translateException(
      final RestClientException exception, final int deviceId) {
    return switch (exception) {
      case RestClientResponseException response -> translateResponse(response, deviceId);
      default -> unavailable(deviceId, exception);
    };
  }

  private RuntimeException translateResponse(
      final RestClientResponseException exception, final int deviceId) {
    return switch (HttpStatus.resolve(exception.getStatusCode().value())) {
      case NOT_FOUND -> new AggregateNotFoundException(new LockId(deviceId));
      case METHOD_NOT_ALLOWED,
          NOT_ACCEPTABLE,
          CONFLICT,
          BAD_GATEWAY,
          SERVICE_UNAVAILABLE,
          GATEWAY_TIMEOUT ->
          unavailable(deviceId, exception);
      case null, default -> new LockOperationFailedException(deviceId, exception);
    };
  }

  private LockTemporarilyUnavailableException unavailable(
      final int deviceId, final RestClientException exception) {
    return new LockTemporarilyUnavailableException(deviceId, exception);
  }
}
