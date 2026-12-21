package org.sanmibuh.ddd.adapter.outbox;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainEvent;
import tools.jackson.databind.json.JsonMapper;

@RequiredArgsConstructor
final class EventPayloadMapper {

  private final JsonMapper jsonMapper;

  String write(final DomainEvent<?> event) {
    return jsonMapper.writeValueAsString(event);
  }

  <E extends DomainEvent<?>> E read(final Class<E> eventType, final String payload) {
    return jsonMapper.readValue(payload, eventType);
  }
}
