package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjectionRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public final class TedeeLockStatusProjectionRepository implements LockStatusProjectionRepository {

  private final LockGateway lockGateway;

  @Override
  public List<LockStatusProjection> findAll() {
    return List.of();
  }
}
