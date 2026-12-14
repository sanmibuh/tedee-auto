package org.sanmibuh.tedee.lock.domain.event;

import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.tedee.lock.domain.vo.BatteryLevelCategory;

public record BatteryLevelReported(
    EventMetadata metadata, Integer aggregateId, String name, BatteryStatus battery)
    implements LockEvent {

  public record BatteryStatus(int level, BatteryLevelCategory category) {}
}
