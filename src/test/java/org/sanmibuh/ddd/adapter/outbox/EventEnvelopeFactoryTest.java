package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.DomainContextMother;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;

class EventEnvelopeFactoryTest {

  private final EventEnvelopeFactory sut = new EventEnvelopeFactory();

  @Test
  void should_deriveEventIdentifier_whenCreatingEnvelope() {
    final var event = new StubEventOccurred(DomainContextMother.metadata(), 1);

    then(sut.create(event, "payload").eventType()).isEqualTo("StubEvent.StubEventOccurred");
  }

  @Test
  void should_reuseEventId_whenCreatingEnvelope() {
    final var event = new StubEventOccurred(DomainContextMother.metadata(), 1);

    then(sut.create(event, "payload").id()).isEqualTo(DomainContextMother.EVENT_ID);
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId) implements StubEvent {}
}
