package org.sanmibuh.tedee.lock.domain.event;

import static org.assertj.core.api.BDDAssertions.then;
import static org.sanmibuh.ddd.event.EventSerializationSupport.concreteEventsIn;
import static org.sanmibuh.ddd.event.EventSerializationSupport.deserialize;
import static org.sanmibuh.ddd.event.EventSerializationSupport.historicalPayload;
import static org.sanmibuh.ddd.event.EventSerializationSupport.serialize;
import static org.sanmibuh.ddd.event.EventSerializationSupport.typeOf;

import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.event.EventSerializationSupport;
import org.sanmibuh.tedee.lock.domain.event.BatteryLevelReported.BatteryStatus;
import org.sanmibuh.tedee.lock.domain.vo.BatteryLevelCategory;
import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

class LockEventSerializationTest {

  private static final String EVENT_PACKAGE = "org.sanmibuh.tedee.lock.domain.event";
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-11T10:15:30Z");

  static Stream<DomainEvent<?>> lockEvents() {
    return Stream.of(
        new LockRequested(metadata(1), 42, "Front door"),
        new LockStatusReported(
            metadata(2), 42, "Front door", LockState.CLOSED, LockJamStatus.JAMMED),
        new BatteryLevelReported(
            metadata(3), 42, "Front door", new BatteryStatus(55, BatteryLevelCategory.MEDIUM)),
        new LockCronExpressionAdded(metadata(4), 42, "Front door", "0 30 23 * * *"),
        new LockCronExpressionRemoved(metadata(10), 42, "Front door", "0 30 23 * * *"),
        new LockConnected(metadata(7), 42, "Front door"),
        new LockDisconnected(metadata(8), 42, "Front door"),
        new LockSettingsChanged(metadata(9), 42, "Front door"));
  }

  @Test
  void should_declareExpectedPayload_whenEveryLockEventExists() {
    final var declaredTypes = lockEvents().map(EventSerializationSupport::typeOf).toList();

    then(concreteEventsIn(EVENT_PACKAGE)).containsExactlyInAnyOrderElementsOf(declaredTypes);
  }

  @ParameterizedTest
  @MethodSource("lockEvents")
  void should_deserializeHistoricalPayload_whenPayloadFormatIsUnchanged(
      final DomainEvent<?> expected) {
    then(deserialize(typeOf(expected), historicalPayload(typeOf(expected)))).isEqualTo(expected);
  }

  @ParameterizedTest
  @MethodSource("lockEvents")
  void should_roundTripPayload_whenEventIsSerialized(final DomainEvent<?> expected) {
    then(deserialize(typeOf(expected), serialize(expected))).isEqualTo(expected);
  }

  private static EventMetadata metadata(final int eventId) {
    return new EventMetadata(
        UUID.fromString("00000000-0000-0000-0000-%012d".formatted(eventId)), OCCURRED_AT, "system");
  }
}
