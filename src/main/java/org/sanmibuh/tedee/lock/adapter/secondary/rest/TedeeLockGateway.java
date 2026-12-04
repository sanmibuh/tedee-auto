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
    try {
      lockApi.postLock(lockId.value());
    } catch (final RestClientException exception) {
      throw translateException(exception, lockId);
    }
  }

  @Override
  public LockView get(final LockId lockId) {
    try {
      return toView(lockApi.getLockById(lockId.value()));
    } catch (final RestClientException exception) {
      throw translateException(exception, lockId);
    }
  }

  @Override
  public List<LockView> findAll() {
    try {
      return lockApi.getLockList().stream().map(this::toView).toList();
    } catch (final RestClientException exception) {
      throw translateException(exception);
    }
  }

  private LockView toView(final LockDetails details) {
    final int deviceId = Objects.requireNonNull(details.getId());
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

  private RuntimeException translateException(final RestClientException exception) {
    return switch (exception) {
      case RestClientResponseException response -> translateResponse(response);
      default -> new LockTemporarilyUnavailableException(exception);
    };
  }

  private RuntimeException translateException(
      final RestClientException exception, final LockId lockId) {
    if (exception instanceof RestClientResponseException response
        && HttpStatus.resolve(response.getStatusCode().value()) == HttpStatus.NOT_FOUND) {
      return new AggregateNotFoundException(lockId);
    }
    return translateException(exception);
  }

  private RuntimeException translateResponse(final RestClientResponseException exception) {
    return switch (HttpStatus.resolve(exception.getStatusCode().value())) {
      case METHOD_NOT_ALLOWED,
          NOT_ACCEPTABLE,
          CONFLICT,
          BAD_GATEWAY,
          SERVICE_UNAVAILABLE,
          GATEWAY_TIMEOUT ->
          new LockTemporarilyUnavailableException(exception);
      case null, default -> new LockOperationFailedException(exception);
    };
  }
}
