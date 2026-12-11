package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.EntitySnapshot;

class EventEnvelopeFactoryTest {

  private final EventEnvelopeFactory sut = new EventEnvelopeFactory();

  @Test
  void should_deriveEventIdentifier_whenCreatingEnvelope() {
    final var event = new StubEvent();
    final var aggregate = new StubAggregate(event);

    then(sut.create(aggregate, event, "payload").eventType()).isEqualTo("StubAggregate.StubEvent");
  }

  record StubEvent() implements TestDomainEvent {}

  record StubId(Integer value) implements AggregateRootId<Integer> {}

  record StubSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  static final class StubAggregate
      extends AggregateRoot<StubId, Integer, StubSnapshot, TestDomainEvent> {

    StubAggregate(final StubEvent event) {
      super(new StubId(1));
      recordEvent(event);
    }

    @Override
    public StubSnapshot snapshot() {
      return new StubSnapshot(id().value());
    }
  }
}
