package org.sanmibuh.tedee.lock.application;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.lock.projection.schedule.LockScheduleProjection;
import org.sanmibuh.tedee.lock.projection.schedule.LockScheduleProjectionRepository;

@RequiredArgsConstructor
public final class GetAllLockSchedulesHandler
    implements QueryHandler<GetAllLockSchedulesQuery, List<LockScheduleProjection>> {

  private final LockScheduleProjectionRepository repository;

  @Override
  public List<LockScheduleProjection> handle(final GetAllLockSchedulesQuery query) {
    return repository.findAll();
  }
}
