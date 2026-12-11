package org.sanmibuh.ddd.adapter;

import java.util.UUID;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.DomainEvent;

final class EventEnvelopeFactory {

  EventEnvelope create(
      final AggregateRoot<?, ?, ?, ?> aggregate, final DomainEvent<?> event, final String payload) {
    final var eventType =
        aggregate.getClass().getSimpleName() + "." + event.getClass().getSimpleName();
    return new EventEnvelope(UUID.randomUUID(), eventType, payload);
  }
}
