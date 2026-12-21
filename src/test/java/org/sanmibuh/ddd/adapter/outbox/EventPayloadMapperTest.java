package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import tools.jackson.databind.json.JsonMapper;

class EventPayloadMapperTest {

  private final EventPayloadMapper sut = new EventPayloadMapper(JsonMapper.builder().build());

  @Test
  void should_serializeEvent_whenWritingPayload() {
    final var event = new StubEventOccurred(metadata(), 42, "Front door");

    then(sut.write(event)).contains("\"aggregateId\":42").contains("\"name\":\"Front door\"");
  }

  @Test
  void should_restoreEvent_whenReadingPayload() {
    final var event = new StubEventOccurred(metadata(), 42, "Front door");

    then(sut.read(StubEventOccurred.class, sut.write(event))).isEqualTo(event);
  }

  private static EventMetadata metadata() {
    return new EventMetadata(
        UUID.fromString("00000000-0000-0000-0000-000000000001"),
        Instant.parse("2026-12-11T10:15:30Z"),
        "tester");
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId, String name)
      implements StubEvent {}
}
