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
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.SneakyThrows;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import nl.altindag.log.LogCaptor;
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
  private static final long BARRIER_TIMEOUT_SECONDS = 1;
  private static final EventMetadata METADATA =
      new EventMetadata(UUID.randomUUID(), Instant.parse("2026-12-11T10:15:30Z"), "tester");

  private final OutboxEventStore store = mock(OutboxEventStore.class);
  private final LockProvider lockProvider = mock(LockProvider.class);
  private final SimpleLock lock = mock(SimpleLock.class);
  private final EventPayloadMapper payloadMapper =
      new EventPayloadMapper(JsonMapper.builder().build());
  private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final OutboxWorker sut = newSut(1);

  private OutboxWorker newSut(final int concurrency) {
    return new OutboxWorker(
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
        concurrency,
        LOCK_LEASE);
  }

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

  @Test
  void should_dispatchAggregatesInParallel_whenConcurrencyAllows() {
    final var barrier = new CyclicBarrier(2);
    beanFactory.addBean("handler", new BarrierHandler(barrier));
    final var first = pending("1");
    final var second = pending("2");
    givenDispatchable(first, second);
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

    newSut(2).processBatch();

    verify(store).archive(first.id());
    verify(store).archive(second.id());
  }

  @Test
  void should_limitParallelDispatch_whenMoreAggregatesThanConcurrency() {
    final var handler = new ConcurrencyTrackingHandler();
    beanFactory.addBean("handler", handler);
    givenDispatchable(
        pending("1"), pending("2"), pending("3"), pending("4"), pending("5"), pending("6"));
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

    newSut(2).processBatch();

    then(handler.maxActive.get()).isLessThanOrEqualTo(2);
  }

  @Test
  void should_logErrorAndContinueWithOtherAggregates_whenDispatchFailsUnexpectedly() {
    beanFactory.addBean("handler", new NoOpHandler());
    final var broken = pending("1");
    final var healthy = pending("2");
    givenDispatchable(broken, healthy);
    final var failure = new IllegalStateException("database unavailable");
    when(store.findHead("StubAggregate", "1", NOW)).thenThrow(failure);
    when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

    try (final var logCaptor = LogCaptor.forClass(OutboxWorker.class)) {
      sut.processBatch();

      then(logCaptor.getLogEvents())
          .singleElement()
          .satisfies(logEvent -> {
            then(logEvent.getLevel()).isEqualTo("ERROR");
            then(logEvent.getFormattedMessage()).contains("StubAggregate").contains("1");
            then(logEvent.getThrowable()).containsSame(failure);
          });
    }
    verify(store).archive(healthy.id());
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

  record BarrierHandler(CyclicBarrier barrier) implements DomainEventHandler<StubEventOccurred> {

    @Override
    @SneakyThrows
    public void handle(final StubEventOccurred event) {
      barrier.await(BARRIER_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
  }

  static final class ConcurrencyTrackingHandler implements DomainEventHandler<StubEventOccurred> {

    private final CyclicBarrier pair = new CyclicBarrier(2);
    private final AtomicInteger active = new AtomicInteger();
    private final AtomicInteger maxActive = new AtomicInteger();

    @Override
    @SneakyThrows
    public void handle(final StubEventOccurred event) {
      maxActive.accumulateAndGet(active.incrementAndGet(), Math::max);
      pair.await(BARRIER_TIMEOUT_SECONDS, TimeUnit.SECONDS);
      active.decrementAndGet();
    }
  }

  static final class NoOpHandler implements DomainEventHandler<StubEventOccurred> {

    @Override
    public void handle(final StubEventOccurred event) {
      // No-op
    }
  }
}
