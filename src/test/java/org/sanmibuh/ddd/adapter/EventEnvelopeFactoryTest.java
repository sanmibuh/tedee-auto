package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;

class EventEnvelopeFactoryTest {

  private final EventEnvelopeFactory sut = new EventEnvelopeFactory();

  @Test
  void should_deriveEventIdentifier_whenCreatingEnvelope() {
    then(sut.create(new StubEventOccurred(DomainContextFixture.metadata(), 1), "payload")
            .eventType())
        .isEqualTo("StubEvent.StubEventOccurred");
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId) implements StubEvent {}
}
