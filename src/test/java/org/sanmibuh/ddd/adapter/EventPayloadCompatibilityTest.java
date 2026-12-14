package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import tools.jackson.databind.json.JsonMapper;

class EventPayloadCompatibilityTest {

  private final EventPayloadMapper sut = new EventPayloadMapper(JsonMapper.builder().build());

  @Test
  void should_deserializeHistoricalPayload_whenPayloadFormatIsUnchanged() {
    final var payload = readFixture("stub-event-occurred-v1.json");

    then(sut.read(StubEventOccurred.class, payload))
        .isEqualTo(
            new StubEventOccurred(
                new EventMetadata(
                    UUID.fromString("00000000-0000-0000-0000-000000000001"),
                    Instant.parse("2026-12-11T10:15:30Z"),
                    "tester"),
                42,
                "Front door"));
  }

  @SneakyThrows
  private static String readFixture(final String name) {
    try (final var stream =
        EventPayloadCompatibilityTest.class.getResourceAsStream("/event-payloads/" + name)) {
      if (stream == null) {
        throw new IllegalStateException("Missing fixture: " + name);
      }
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId, String name)
      implements StubEvent {}
}
