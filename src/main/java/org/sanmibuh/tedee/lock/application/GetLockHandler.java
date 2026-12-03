package org.sanmibuh.tedee.lock.application;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.lock.projection.LockProjection;
import org.sanmibuh.tedee.lock.projection.LockProjectionRepository;

@RequiredArgsConstructor
public final class GetLockHandler implements QueryHandler<GetLockQuery, LockProjection> {

  private final LockProjectionRepository repository;

  @Override
  public LockProjection handle(final GetLockQuery query) {
    throw new UnsupportedOperationException();
  }
}
