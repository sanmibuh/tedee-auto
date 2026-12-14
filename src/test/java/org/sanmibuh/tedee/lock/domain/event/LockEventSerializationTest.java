package org.sanmibuh.tedee.lock.domain.event;

import static org.sanmibuh.ddd.event.EventSerializationVerifier.forPackage;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.tedee.lock.domain.event.BatteryLevelReported.BatteryStatus;
import org.sanmibuh.tedee.lock.domain.vo.BatteryLevelCategory;
import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

class LockEventSerializationTest {

  private static final Instant OCCURRED_AT = Instant.parse("2026-12-11T10:15:30Z");

  @Test
  void should_serializeEveryLockEvent_whenRoundTrippingHistoricalPayloads() {
    forPackage("org.sanmibuh.tedee.lock.domain.event")
        .expecting(LockRequested.class, () -> new LockRequested(metadata(1), 42, "Front door"))
        .expecting(
            LockStatusReported.class,
            () ->
                new LockStatusReported(
                    metadata(2), 42, "Front door", LockState.CLOSED, LockJamStatus.JAMMED))
        .expecting(
            BatteryLevelReported.class,
            () ->
                new BatteryLevelReported(
                    metadata(3),
                    42,
                    "Front door",
                    new BatteryStatus(55, BatteryLevelCategory.MEDIUM)))
        .expecting(
            LockCronExpressionAdded.class,
            () -> new LockCronExpressionAdded(metadata(4), 42, "Front door", "0 30 23 * * *"))
        .expecting(
            LockCronExpressionRemoved.class,
            () -> new LockCronExpressionRemoved(metadata(10), 42, "Front door", "0 30 23 * * *"))
        .expecting(LockConnected.class, () -> new LockConnected(metadata(7), 42, "Front door"))
        .expecting(
            LockDisconnected.class, () -> new LockDisconnected(metadata(8), 42, "Front door"))
        .expecting(
            LockSettingsChanged.class, () -> new LockSettingsChanged(metadata(9), 42, "Front door"))
        .verify();
  }

  private static EventMetadata metadata(final int eventId) {
    return new EventMetadata(
        UUID.fromString("00000000-0000-0000-0000-%012d".formatted(eventId)), OCCURRED_AT, "system");
  }
}
