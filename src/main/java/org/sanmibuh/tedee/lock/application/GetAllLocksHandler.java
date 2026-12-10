package org.sanmibuh.tedee.lock.application;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjection;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjectionRepository;

@RequiredArgsConstructor
public final class GetAllLocksHandler
    implements QueryHandler<GetAllLocksQuery, List<LockCronProjection>> {

  private final LockCronProjectionRepository repository;

  @Override
  public List<LockCronProjection> handle(final GetAllLocksQuery query) {
    return repository.findAll();
  }
}
