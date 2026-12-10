package org.sanmibuh.tedee.lock.projection.status;

import java.util.Optional;
import org.immutables.value.Value;

@Value.Immutable
public interface LockStatusProjection {

  int id();

  String name();

  String state();

  Optional<Boolean> connected();

  Optional<BatteryStatus> battery();

  record BatteryStatus(int level, String category) {}
}
