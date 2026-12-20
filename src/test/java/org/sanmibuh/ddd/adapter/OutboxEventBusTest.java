package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.DomainContextMother;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.EntitySnapshot;

class OutboxEventBusTest {

  private final OutboxEventBus sut =
      new OutboxEventBus(new EventSubscriptionValidator(event -> false));

  @Test
  void should_rejectEvent_whenRequiredSubscriberIsMissing() {
    thenThrownBy(() -> sut.publish(new StubAggregate()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(StubEvent.class.getName());
  }

  record StubEvent() implements TestDomainEvent {}

  record StubId(Integer value) implements AggregateRootId<Integer> {}

  record StubSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  static final class StubAggregate
      extends AggregateRoot<StubId, Integer, StubSnapshot, TestDomainEvent> {

    StubAggregate() {
      super(new StubId(1), DomainContextMother.context());
      recordEvent(new StubEvent());
    }

    @Override
    public StubSnapshot snapshot() {
      return new StubSnapshot(id().value());
    }
  }
}
