package org.sanmibuh.tedee.lock.adapter.secondary.rest;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.tedee.lock.domain.vo.BatteryIndicator;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection.BatteryStatus;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjectionRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public final class TedeeLockStatusProjectionRepository implements LockStatusProjectionRepository {

  private final LockGateway lockGateway;

  @Override
  public List<LockStatusProjection> findAll() {
    return lockGateway.findAll().stream().map(this::toProjection).toList();
  }

  private LockStatusProjection toProjection(final LockView view) {
    return new LockStatusProjection(
        view.id(),
        view.name(),
        view.state().name().toLowerCase(Locale.ROOT),
        Optional.ofNullable(view.connected()),
        Optional.ofNullable(view.batteryLevel()).map(this::toBatteryStatus));
  }

  private BatteryStatus toBatteryStatus(final int batteryLevel) {
    final var indicator = new BatteryIndicator(batteryLevel);
    return new BatteryStatus(
        indicator.getLevel().value(), indicator.getCategory().name().toLowerCase(Locale.ROOT));
  }
}
