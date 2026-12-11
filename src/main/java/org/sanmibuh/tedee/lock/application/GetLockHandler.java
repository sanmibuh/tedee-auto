package org.sanmibuh.tedee.lock.application;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjection;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjectionRepository;

@RequiredArgsConstructor
public final class GetLockHandler implements QueryHandler<GetLockQuery, LockCronProjection> {

  private final LockCronProjectionRepository repository;

  @Override
  public LockCronProjection handle(final GetLockQuery query) {
    return repository.get(query.deviceId());
  }
}
