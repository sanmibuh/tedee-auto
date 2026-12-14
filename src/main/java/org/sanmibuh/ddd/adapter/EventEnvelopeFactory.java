package org.sanmibuh.ddd.adapter;

import java.util.Arrays;
import java.util.UUID;
import org.sanmibuh.ddd.domain.DomainEvent;

final class EventEnvelopeFactory {

  private static Class<?> markerOf(final DomainEvent<?> event) {
    return Arrays.stream(event.getClass().getInterfaces())
        .filter(DomainEvent.class::isAssignableFrom)
        .findFirst()
        .orElseThrow(() ->
            new IllegalStateException(
                "Domain event %s must implement an aggregate event marker"
                    .formatted(event.getClass().getName())));
  }

  EventEnvelope create(final DomainEvent<?> event, final String payload) {
    final var eventType = markerOf(event).getSimpleName() + "." + event.getClass().getSimpleName();
    return new EventEnvelope(UUID.randomUUID(), eventType, payload);
  }
}
