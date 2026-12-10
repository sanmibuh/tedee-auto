package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import com.tedee.bridge.client.api.LockApi;
import com.tedee.bridge.client.model.LockDetails;
import com.tedee.bridge.client.model.LockDetails.IsConnectedEnum;
import com.tedee.bridge.client.model.LockDetails.StateEnum;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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
    return ImmutableLockView.builder()
        .id(deviceId)
        .name(StringUtils.hasText(details.getName()) ? details.getName() : String.valueOf(deviceId))
        .state(toState(details.getState()))
        .connected(toConnected(details.getIsConnected()))
        .batteryLevel(toBatteryLevel(details.getBatteryLevel()))
        .build();
  }

  private LockState toState(@Nullable final StateEnum bridgeState) {
    return bridgeState == null
        ? LockState.UNKNOWN
        : LockState.fromBridgeCode(bridgeState.getValue());
  }

  private Optional<Boolean> toConnected(@Nullable final IsConnectedEnum isConnected) {
    return Optional.ofNullable(isConnected).map(IsConnectedEnum.NUMBER_1::equals);
  }

  private Optional<Integer> toBatteryLevel(@Nullable final Integer batteryLevel) {
    return Optional.ofNullable(batteryLevel).filter(level -> level >= 0 && level <= 100);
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
