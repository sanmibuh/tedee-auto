package org.sanmibuh.tedee.lock.application;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.lock.projection.LockProjectionRepository;
import org.sanmibuh.tedee.lock.projection.LockScheduleProjection;

@RequiredArgsConstructor
public final class GetAllLockSchedulesHandler
    implements QueryHandler<GetAllLockSchedulesQuery, List<LockScheduleProjection>> {

  private final LockProjectionRepository repository;

  @Override
  public List<LockScheduleProjection> handle(final GetAllLockSchedulesQuery query) {
    return repository.findAllSchedules();
  }
}
