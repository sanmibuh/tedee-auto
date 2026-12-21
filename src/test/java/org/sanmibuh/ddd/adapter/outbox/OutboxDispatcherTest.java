package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

class OutboxDispatcherTest {

  private static final EventMetadata METADATA =
      new EventMetadata(UUID.randomUUID(), Instant.parse("2026-12-11T10:15:30Z"), "tester");
  private static final StubEventOccurred EVENT = new StubEventOccurred(METADATA, 42, "Front door");

  private final OutboxEventStore store = mock(OutboxEventStore.class);
  private final EventPayloadMapper payloadMapper =
      new EventPayloadMapper(JsonMapper.builder().build());
  private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
  private final RecordingHandler handler = new RecordingHandler();
  private final OutboxDispatcher sut =
      new OutboxDispatcher(
          store,
          new EventTypeResolver(List.of(StubEventOccurred.class)),
          payloadMapper,
          new EventSubscriberResolver(beanFactory),
          TransactionOperations.withoutTransaction());

  @Test
  void should_deliverEventToHandler_whenHandlerIsRegistered() {
    beanFactory.addBean("handler", handler);

    sut.dispatch(pending());

    then(handler.handled).containsExactly(EVENT);
  }

  @Test
  void should_archiveEvent_whenAllHandlersSucceed() {
    beanFactory.addBean("handler", handler);
    final var pending = pending();

    sut.dispatch(pending);

    verify(store).archive(pending.id());
  }

  private PendingEvent pending() {
    return new PendingEvent(
        UUID.randomUUID(),
        "StubAggregate",
        "42",
        1,
        EventTypeResolver.identifierOf(EVENT),
        payloadMapper.write(EVENT));
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId, String name)
      implements StubEvent {}

  static final class RecordingHandler implements DomainEventHandler<StubEventOccurred> {

    private final List<StubEventOccurred> handled = new ArrayList<>();

    @Override
    public void handle(final StubEventOccurred event) {
      handled.add(event);
    }
  }
}
