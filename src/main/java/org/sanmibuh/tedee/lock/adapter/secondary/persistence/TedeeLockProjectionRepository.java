package org.sanmibuh.tedee.lock.adapter.secondary.persistence;

import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockGateway;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockView;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.projection.LockProjection;
import org.sanmibuh.tedee.lock.projection.LockProjectionRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public final class TedeeLockProjectionRepository implements LockProjectionRepository {

  private final LockJpaRepository jpaRepository;
  private final LockGateway lockGateway;

  @Override
  public LockProjection get(final LockId lockId) {
    final var view = lockGateway.get(lockId);
    final var cronExpressions =
        jpaRepository.findAllById(List.of(lockId.value())).stream()
            .map(LockJpaEntity::getCronExpressions)
            .flatMap(java.util.Set::stream)
            .toList();
    return new LockProjection(view.id(), view.name(), cronExpressions);
  }

  @Override
  public List<LockProjection> findAll() {
    final var views = lockGateway.findAll();
    final var ids = views.stream().map(LockView::id).toList();
    final var cronExpressionsByLockId =
        jpaRepository.findAllById(ids).stream()
            .collect(
                Collectors.toMap(
                    LockJpaEntity::getId, entity -> List.copyOf(entity.getCronExpressions())));
    return views.stream()
        .map(
            view ->
                new LockProjection(
                    view.id(),
                    view.name(),
                    cronExpressionsByLockId.getOrDefault(view.id(), List.of())))
        .toList();
  }
}
