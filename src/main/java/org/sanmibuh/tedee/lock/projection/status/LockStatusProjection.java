package org.sanmibuh.tedee.lock.projection.status;

import java.util.Optional;

public record LockStatusProjection(
    int id,
    String name,
    String state,
    Optional<Boolean> connected,
    Optional<BatteryStatus> battery) {

  public record BatteryStatus(int level, String category) {}
}
