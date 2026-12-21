package org.sanmibuh.ddd.adapter.outbox;

import org.sanmibuh.ddd.domain.DomainEvent;

final class EventEnvelopeFactory {

  EventEnvelope create(final DomainEvent<?> event, final String payload) {
    return new EventEnvelope(
        event.metadata().eventId(), EventTypeResolver.identifierOf(event), payload);
  }
}
