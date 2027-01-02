package org.sanmibuh.ddd.adapter.outbox;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.port.EventBus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
final class OutboxEventBus implements EventBus {

  private final OutboxEventStore store;
  private final EventPayloadMapper payloadMapper;
  private final EventEnvelopeFactory envelopeFactory;
  private final OutboxPostCommitSignal postCommitSignal;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void publish(final AggregateRoot<?, ?, ?, ?> aggregate) {
    final var events =
        aggregate.domainEvents().stream()
            .map(event -> envelopeFactory.create(event, payloadMapper.write(event)))
            .toList();
    store.append(aggregate.getClass().getSimpleName(), aggregate.id().value().toString(), events);
    postCommitSignal.signal();
  }
}
