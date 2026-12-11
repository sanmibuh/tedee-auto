package org.sanmibuh.ddd.adapter;

import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.DomainEvent;

final class EventEnvelopeFactory {

  EventEnvelope create(
      final AggregateRoot<?, ?, ?> aggregate, final DomainEvent event, final String payload) {
    throw new UnsupportedOperationException();
  }
}
