package org.sanmibuh.tedee.lock.application;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.tedee.lock.projection.LockProjection;
import org.sanmibuh.tedee.lock.projection.LockProjectionRepository;

@RequiredArgsConstructor
public final class GetAllLocksHandler
    implements QueryHandler<GetAllLocksQuery, List<LockProjection>> {

  private final LockProjectionRepository repository;

  @Override
  public List<LockProjection> handle(final GetAllLocksQuery query) {
    throw new UnsupportedOperationException();
  }
}
