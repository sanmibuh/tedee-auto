package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;

class EventEnvelopeFactoryTest {

  private final EventEnvelopeFactory sut = new EventEnvelopeFactory();

  @Test
  void should_deriveEventIdentifier_whenCreatingEnvelope() {
    then(sut.create(new StubEventOccurred(1), "payload").eventType())
        .isEqualTo("StubEvent.StubEventOccurred");
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(Integer aggregateId) implements StubEvent {}
}
