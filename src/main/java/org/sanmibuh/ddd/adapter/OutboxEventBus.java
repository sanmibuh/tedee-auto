package org.sanmibuh.ddd.adapter;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.port.EventBus;

@RequiredArgsConstructor
final class OutboxEventBus implements EventBus {

  private final OutboxEventStore store;
  private final EventPayloadMapper payloadMapper;
  private final EventEnvelopeFactory envelopeFactory;

  @Override
  public void publish(final AggregateRoot<?, ?, ?, ?> aggregate) {
    throw new UnsupportedOperationException();
  }
}
