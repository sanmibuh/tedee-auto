package org.sanmibuh.tedee.lock.application;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjectionRepository;

@RequiredArgsConstructor
public final class GetAllLockStatusesHandler
    implements QueryHandler<GetAllLockStatusesQuery, List<LockStatusProjection>> {

  private final LockStatusProjectionRepository repository;

  @Override
  public List<LockStatusProjection> handle(final GetAllLockStatusesQuery query) {
    return repository.findAll();
  }
}
