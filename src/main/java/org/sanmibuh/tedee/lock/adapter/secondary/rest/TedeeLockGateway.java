package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import com.tedee.bridge.client.api.LockApi;
import com.tedee.bridge.client.model.LockDetails;
import com.tedee.bridge.client.model.LockDetails.IsConnectedEnum;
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
import org.sanmibuh.tedee.rest.TedeeRestExceptionTranslator;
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
        toState(details.getState()),
        toConnected(details.getIsConnected()),
        toBatteryLevel(details.getBatteryLevel()));
  }

  private LockState toState(@Nullable final StateEnum bridgeState) {
    return bridgeState == null
        ? LockState.UNKNOWN
        : LockState.fromBridgeCode(bridgeState.getValue());
  }

  private @Nullable Boolean toConnected(@Nullable final IsConnectedEnum isConnected) {
    return isConnected == null ? null : isConnected == IsConnectedEnum.NUMBER_1;
  }

  private @Nullable Integer toBatteryLevel(@Nullable final Integer batteryLevel) {
    return batteryLevel != null && batteryLevel >= 0 && batteryLevel <= 100 ? batteryLevel : null;
  }

  private RuntimeException translateException(final RestClientException exception) {
    return TedeeRestExceptionTranslator.translate(
        exception, LockTemporarilyUnavailableException::new, LockOperationFailedException::new);
  }

  private RuntimeException translateException(
      final RestClientException exception, final LockId lockId) {
    if (exception instanceof RestClientResponseException response
        && HttpStatus.resolve(response.getStatusCode().value()) == HttpStatus.NOT_FOUND) {
      return new AggregateNotFoundException(lockId);
    }
    return translateException(exception);
  }
}
