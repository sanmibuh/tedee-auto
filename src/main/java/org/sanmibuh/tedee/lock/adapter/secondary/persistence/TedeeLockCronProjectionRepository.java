package org.sanmibuh.tedee.lock.adapter.secondary.persistence;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockGateway;
import org.sanmibuh.tedee.lock.adapter.secondary.rest.LockView;
import org.sanmibuh.tedee.lock.domain.vo.LockId;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjection;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjectionRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public final class TedeeLockCronProjectionRepository implements LockCronProjectionRepository {

  private final LockJpaRepository jpaRepository;
  private final LockGateway lockGateway;

  @Override
  public LockCronProjection get(final int deviceId) {
    final var view = lockGateway.get(new LockId(deviceId));
    final var cronExpressions =
        jpaRepository.findAllById(List.of(deviceId)).stream()
            .map(LockJpaEntity::getCronExpressions)
            .flatMap(Set::stream)
            .toList();
    return new LockCronProjection(view.id(), view.name(), cronExpressions);
  }

  @Override
  public List<LockCronProjection> findAll() {
    final var views = lockGateway.findAll();
    final var ids = views.stream().map(LockView::id).toList();
    final var cronExpressionsByLockId =
        jpaRepository.findAllById(ids).stream()
            .collect(
                Collectors.toMap(
                    LockJpaEntity::getId, entity -> List.copyOf(entity.getCronExpressions())));
    return views.stream()
        .map(view ->
            new LockCronProjection(
                view.id(), view.name(), cronExpressionsByLockId.getOrDefault(view.id(), List.of())))
        .toList();
  }
}
