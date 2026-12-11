package org.sanmibuh.tedee.lock.adapter.secondary.persistence;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.lock.projection.schedule.LockScheduleProjection;
import org.sanmibuh.tedee.lock.projection.schedule.LockScheduleProjectionRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public final class TedeeLockScheduleProjectionRepository
    implements LockScheduleProjectionRepository {

  private final LockJpaRepository jpaRepository;

  @Override
  public List<LockScheduleProjection> findAll() {
    return jpaRepository.findAll().stream()
        .map(entity ->
            new LockScheduleProjection(entity.getId(), List.copyOf(entity.getCronExpressions())))
        .toList();
  }
}
