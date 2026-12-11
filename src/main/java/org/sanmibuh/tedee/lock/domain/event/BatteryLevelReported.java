package org.sanmibuh.tedee.lock.domain.event;

import org.sanmibuh.tedee.lock.domain.vo.BatteryLevelCategory;

public record BatteryLevelReported(Integer aggregateId, String name, BatteryStatus battery)
    implements LockEvent {

  public record BatteryStatus(int level, BatteryLevelCategory category) {}
}
