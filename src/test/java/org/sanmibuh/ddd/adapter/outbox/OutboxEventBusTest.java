package org.sanmibuh.ddd.adapter.outbox;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.DomainContextMother;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.EntitySnapshot;
import org.sanmibuh.ddd.domain.EventMetadata;
import tools.jackson.databind.json.JsonMapper;

class OutboxEventBusTest {

  private final OutboxEventStore store = mock(OutboxEventStore.class);
  private final EventPayloadMapper payloadMapper =
      new EventPayloadMapper(JsonMapper.builder().build());
  private final OutboxPostCommitSignal postCommitSignal = mock(OutboxPostCommitSignal.class);
  private final OutboxEventBus sut =
      new OutboxEventBus(store, payloadMapper, new EventEnvelopeFactory(), postCommitSignal);

  @Test
  void should_storeEvent_whenAggregateIsPublished() {
    final var event = new StubEventOccurred(DomainContextMother.metadata(), 42);
    final var expected =
        new EventEnvelope(
            DomainContextMother.EVENT_ID,
            "TestDomainEvent.StubEventOccurred",
            payloadMapper.write(event));

    sut.publish(new StubAggregate(event));

    verify(store).append("StubAggregate", "42", List.of(expected));
  }

  @Test
  void should_signalDispatcher_whenEventsAreStored() {
    final var event = new StubEventOccurred(DomainContextMother.metadata(), 42);

    sut.publish(new StubAggregate(event));

    final var inOrder = inOrder(store, postCommitSignal);
    inOrder.verify(store).append(anyString(), anyString(), anyList());
    inOrder.verify(postCommitSignal).signal();
  }

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId)
      implements TestDomainEvent {}

  record StubId(Integer value) implements AggregateRootId<Integer> {}

  record StubSnapshot(Integer id) implements EntitySnapshot<Integer> {}

  static final class StubAggregate
      extends AggregateRoot<StubId, Integer, StubSnapshot, TestDomainEvent> {

    StubAggregate(final StubEventOccurred event) {
      super(new StubId(42), DomainContextMother.context());
      recordEvent(event);
    }

    @Override
    public StubSnapshot snapshot() {
      return new StubSnapshot(id().value());
    }
  }
}
