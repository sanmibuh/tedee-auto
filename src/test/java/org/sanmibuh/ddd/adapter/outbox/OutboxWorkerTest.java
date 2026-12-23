package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

class OutboxWorkerTest {

  private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
  private static final Duration LOCK_LEASE = Duration.ofMinutes(1);
  private static final int BATCH_SIZE = 7;
  private static final EventMetadata METADATA =
      new EventMetadata(UUID.randomUUID(), Instant.parse("2026-12-11T10:15:30Z"), "tester");

  private final OutboxEventStore store = mock(OutboxEventStore.class);
  private final LockProvider lockProvider = mock(LockProvider.class);
  private final SimpleLock lock = mock(SimpleLock.class);
  private final EventPayloadMapper payloadMapper =
      new EventPayloadMapper(JsonMapper.builder().build());
  private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final OutboxWorker sut =
      new OutboxWorker(
          store,
          lockProvider,
          new OutboxDispatcher(
              store,
              new EventTypeResolver(List.of(StubEventOccurred.class)),
              payloadMapper,
              new EventSubscriberResolver(beanFactory),
              TransactionOperations.withoutTransaction(),
              clock,
              Duration.ofSeconds(30)),
          clock,
          BATCH_SIZE,
          LOCK_LEASE);

  @Test
  void should_dispatchHeadEventOfEachAggregate_whenLocksAreAvailable() {
    beanFactory.addBean("handler", new NoOpHandler());
    final var first = pending("1");
    final var second = pending("2");
    givenDispatchable(first, second);
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

    sut.processBatch();

    verify(store).archive(first.id());
    verify(store).archive(second.id());
  }

  @Test
  void should_requestConfiguredBatchSize_whenProcessingBatch() {
    sut.processBatch();

    verify(store).findDispatchable(NOW, BATCH_SIZE);
  }

  @Test
  void should_lockAggregateByIdentity_whenDispatchingItsEvent() {
    beanFactory.addBean("handler", new NoOpHandler());
    givenDispatchable(pending("1"));
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

    sut.processBatch();

    final var captor = ArgumentCaptor.forClass(LockConfiguration.class);
    verify(lockProvider).lock(captor.capture());
    then(captor.getValue().getName()).isEqualTo("outbox-StubAggregate-1");
  }

  @Test
  void should_skipAggregate_whenItsLockIsNotAvailable() {
    beanFactory.addBean("handler", new NoOpHandler());
    final var locked = pending("1");
    final var free = pending("2");
    givenDispatchable(locked, free);
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));
    when(lockProvider.lock(argThat(configuration -> configuration.getName().endsWith("-1"))))
        .thenReturn(Optional.empty());

    sut.processBatch();

    verify(store, never()).archive(locked.id());
    verify(store).archive(free.id());
  }

  @Test
  void should_skipEvent_whenItIsNoLongerTheHeadAfterLocking() {
    beanFactory.addBean("handler", new NoOpHandler());
    final var stale = pending("1");
    when(store.findDispatchable(NOW, BATCH_SIZE)).thenReturn(List.of(stale));
    when(store.findHead("StubAggregate", "1", NOW)).thenReturn(Optional.empty());
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

    sut.processBatch();

    verify(store, never()).archive(stale.id());
  }

  @Test
  void should_unlockAggregate_whenDispatchIsFinished() {
    beanFactory.addBean("handler", new NoOpHandler());
    givenDispatchable(pending("1"));
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

    sut.processBatch();

    verify(lock).unlock();
  }

  private void givenDispatchable(final PendingEvent... events) {
    when(store.findDispatchable(NOW, BATCH_SIZE)).thenReturn(List.of(events));
    for (final var event : events) {
      when(store.findHead(event.aggregateType(), event.aggregateId(), NOW))
          .thenReturn(Optional.of(event));
    }
  }

  private PendingEvent pending(final String aggregateId) {
    final var event = new StubEventOccurred(METADATA, 42, "Front door");
    return new PendingEvent(
        UUID.randomUUID(),
        "StubAggregate",
        aggregateId,
        1,
        EventTypeResolver.identifierOf(event),
        payloadMapper.write(event));
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId, String name)
      implements StubEvent {}

  static final class NoOpHandler implements DomainEventHandler<StubEventOccurred> {

    @Override
    public void handle(final StubEventOccurred event) {
      // No-op
    }
  }
}
