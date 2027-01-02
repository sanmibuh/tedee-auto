package org.sanmibuh.ddd.adapter.outbox;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.sanmibuh.ddd.adapter.outbox.OutboxTestHarness.TIMEOUT;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@TestPropertySource(
    properties = "spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000")
@Import(JdbcOutboxEventStore.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxDispatchIntegrationTest {

  @InjectSoftAssertions BDDSoftAssertions softly;
  @Autowired OutboxEventStore store;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;

  private OutboxTestHarness harness;

  private static long findHeadCalls(final OutboxEventStore mockStore) {
    return mockingDetails(mockStore).getInvocations().stream()
        .filter(invocation -> invocation.getMethod().getName().equals("findHead"))
        .count();
  }

  @BeforeEach
  void setUp() {
    harness = new OutboxTestHarness(store, jdbcTemplate, transactionManager);
  }

  @AfterEach
  void cleanUp() {
    harness.cleanUp();
  }

  @Test
  @AssertHibernateSQLCount
  void should_deliverEachEventOnceInOrder_whenWorkersCompeteForSeveralAggregates() {
    final var ids = IntStream.range(0, 5).mapToObj(index -> harness.newAggregateId()).toList();
    ids.forEach(id -> harness.publish(id, 0, 1, 2, 3));
    final var workers =
        List.of(harness.newWorker(harness.handler()), harness.newWorker(harness.handler()));

    harness.drainConcurrently(ids, workers);

    ids.forEach(id -> softly.then(harness.sequencesOf(id)).containsExactly(0, 1, 2, 3));
    softly.then(harness.archivedCount(ids)).isEqualTo(20);
  }

  @Test
  @AssertHibernateSQLCount
  void should_recordAttempt_whenDeliverySucceedsOnFirstTry() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);
    final var worker = harness.newWorker(harness.handler());

    worker.processBatch();

    softly.then(harness.archivedAttemptCountsOf(id)).containsExactly(1, 1);
    softly.then(harness.archivedWithLastAttemptCount(id)).isEqualTo(2);
  }

  @Test
  @AssertHibernateSQLCount
  void should_deliverAllEventsOfAggregateInOnePass_whenSeveralArePending() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1, 2, 3, 4);
    final var worker = harness.newWorker(harness.handler());

    worker.processBatch();

    softly.then(harness.sequencesOf(id)).containsExactly(0, 1, 2, 3, 4);
    softly.then(harness.pendingCount(List.of(id))).isZero();
  }

  @Test
  @AssertHibernateSQLCount
  void should_limitEventsPerAggregateInOnePass_whenBacklogExceedsBatchSize() {
    final var id = harness.newAggregateId();
    harness.publish(id, IntStream.range(0, 11).toArray());
    final var worker = harness.newWorker(harness.handler());

    worker.processBatch();

    softly
        .then(harness.sequencesOf(id))
        .containsExactlyElementsOf(IntStream.range(0, 10).boxed().toList());
    softly.then(harness.pendingCount(List.of(id))).isEqualTo(1);
  }

  @Test
  @AssertHibernateSQLCount
  void should_archiveEvent_whenNoHandlerIsRegisteredButNoneIsRequired() {
    final var id = harness.newAggregateId();
    harness.publishOptedOut(id);
    final var worker = harness.newWorker();

    worker.processBatch();

    softly.then(harness.archivedCount(List.of(id))).isEqualTo(1);
    softly.then(harness.pendingCount(List.of(id))).isZero();
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_deliverInPositionOrder_whenProducersPublishConcurrently() {
    final var id = harness.newAggregateId();
    final var worker = harness.newWorker(harness.handler());
    try (final var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      final var producers =
          IntStream.range(0, 3)
              .mapToObj(producer ->
                  CompletableFuture.runAsync(
                      () -> harness.publish(id, producer * 10, producer * 10 + 1), executor))
              .toList();
      try {
        await()
            .atMost(TIMEOUT)
            .until(() -> {
              producers.stream()
                  .filter(CompletableFuture::isCompletedExceptionally)
                  .forEach(CompletableFuture::join);
              worker.processBatch();
              return harness.archivedCount(List.of(id)) == 6;
            });
      } finally {
        CompletableFuture.allOf(producers.toArray(CompletableFuture[]::new))
            .get(TIMEOUT.toSeconds(), SECONDS);
      }
    }

    final var expected =
        jdbcTemplate.queryForList(
            "SELECT event_id FROM outbox_archive WHERE aggregate_id = ? ORDER BY aggregate_position",
            UUID.class,
            id);
    softly
        .then(harness.deliveries())
        .extracting(OutboxTestHarness.Delivery::eventId)
        .containsExactlyElementsOf(expected);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_progressOtherAggregatesAndNotRepeatEvent_whenHandlerRunsLong() {
    final var slowId = harness.newAggregateId();
    final var fastId = harness.newAggregateId();
    final var entered = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    harness.publish(slowId, 0, 1);
    harness.publish(fastId, 0);
    final var handler =
        harness.handler(event -> {
          if (event.aggregateId().toString().equals(slowId) && event.sequence() == 0) {
            entered.complete(null);
            release.join();
          }
        });
    final var firstWorker = harness.newWorker(handler);
    final var secondWorker = harness.newWorker(handler);

    final var running = CompletableFuture.runAsync(firstWorker::processBatch);
    final List<Integer> deliveredWhileRunning;
    try {
      entered.get(TIMEOUT.toSeconds(), SECONDS);
      await().atMost(TIMEOUT).until(() -> harness.archivedCount(List.of(fastId)) == 1);
      secondWorker.processBatch();
      deliveredWhileRunning = harness.sequencesOf(slowId);
    } finally {
      release.complete(null);
      running.get(TIMEOUT.toSeconds(), SECONDS);
    }
    harness.drainConcurrently(List.of(slowId), List.of(firstWorker));

    softly.then(deliveredWhileRunning).containsExactly(0);
    softly.then(harness.sequencesOf(slowId)).containsExactly(0, 1);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_notExceedConcurrency_whenTriggeredRepeatedlyWhileHandlersRun() {
    final var ids = IntStream.range(0, 10).mapToObj(index -> harness.newAggregateId()).toList();
    ids.forEach(id -> harness.publish(id, 0));
    final var running = new AtomicInteger();
    final var maxRunning = new AtomicInteger();
    final var release = new CompletableFuture<Void>();
    final var worker =
        harness.newWorker(
            harness.handler(event -> {
              maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
              release.join();
              running.decrementAndGet();
            }));
    try {
      worker.trigger();
      await().atMost(TIMEOUT).until(() -> running.get() > 0);
      worker.trigger();
      worker.trigger();

      await()
          .during(Duration.ofMillis(300))
          .atMost(TIMEOUT)
          .until(() -> running.get() == OutboxTestHarness.CONCURRENCY);
    } finally {
      release.complete(null);
    }
    harness.drainConcurrently(ids, List.of(worker));

    softly.then(maxRunning).hasValue(OutboxTestHarness.CONCURRENCY);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_keepDispatchingOtherAggregates_whenTriggeredWhileAHandlerHangs() {
    final var hungId = harness.newAggregateId();
    final var otherId = harness.newAggregateId();
    harness.publish(hungId, 0);
    final var entered = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    final var worker =
        harness.newWorker(
            harness.handler(event -> {
              if (event.aggregateId().toString().equals(hungId)) {
                entered.complete(null);
                release.join();
              }
            }));
    try {
      worker.trigger();
      entered.get(TIMEOUT.toSeconds(), SECONDS);
      harness.publish(otherId, 0);

      worker.trigger();

      await().atMost(TIMEOUT).until(() -> harness.archivedCount(List.of(otherId)) == 1);
      softly.then(harness.archivedCount(List.of(hungId))).isZero();
    } finally {
      release.complete(null);
    }
    harness.drainConcurrently(List.of(hungId), List.of(worker));
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_notResubmitAggregates_whenTheyAreAlreadyQueued() {
    final var ids =
        IntStream.rangeClosed(0, OutboxTestHarness.CONCURRENCY)
            .mapToObj(index -> harness.newAggregateId())
            .toList();
    ids.forEach(id -> harness.publish(id, 0));
    final var running = new AtomicInteger();
    final var release = new CompletableFuture<Void>();
    final var worker =
        harness.newWorker(
            harness.handler(event -> {
              running.incrementAndGet();
              release.join();
            }));
    try {
      worker.trigger();
      await().atMost(TIMEOUT).until(() -> running.get() == OutboxTestHarness.CONCURRENCY);

      CompletableFuture.runAsync(worker::processBatch).get(TIMEOUT.toSeconds(), SECONDS);
    } finally {
      release.complete(null);
    }
    harness.drainConcurrently(ids, List.of(worker));
  }

  @Test
  @AssertHibernateSQLCount
  void should_rejectNewDispatches_whenWorkerIsClosed() {
    harness.publish(harness.newAggregateId(), 0);
    final var worker = harness.newWorker(harness.handler());

    worker.close();

    thenThrownBy(worker::processBatch).isInstanceOf(RejectedExecutionException.class);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_coalesceSelections_whenTriggeredRepeatedlyWhileOneIsRunning() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var selections = new AtomicInteger();
    final var selecting = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    final var slowStore = mock(OutboxEventStore.class, delegatesTo(store));
    doAnswer(
            invocation -> {
              if (selections.incrementAndGet() == 1) {
                selecting.complete(null);
                release.join();
              }
              return store.findDispatchable(invocation.getArgument(0), invocation.getArgument(1));
            })
        .when(slowStore)
        .findDispatchable(any(), anyInt());
    final var worker = harness.newWorker(slowStore, Duration.ofSeconds(1), harness.handler());
    final var firstTrigger = CompletableFuture.runAsync(worker::trigger);
    try {
      selecting.get(TIMEOUT.toSeconds(), SECONDS);

      IntStream.range(0, 50).forEach(index -> worker.trigger());
    } finally {
      release.complete(null);
      firstTrigger.get(TIMEOUT.toSeconds(), SECONDS);
    }
    await().atMost(TIMEOUT).until(() -> harness.archivedCount(List.of(id)) == 1);

    softly.then(selections).hasValueLessThanOrEqualTo(2);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_finishRunningDeliveries_whenWorkerIsClosed() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var entered = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    final var worker =
        harness.newWorker(
            harness.handler(event -> {
              entered.complete(null);
              release.join();
            }));
    CompletableFuture<Void> closing = CompletableFuture.completedFuture(null);
    try {
      worker.trigger();
      entered.get(TIMEOUT.toSeconds(), SECONDS);

      closing = CompletableFuture.runAsync(worker::close);

      final var stillClosing = closing;
      await().during(Duration.ofMillis(300)).atMost(TIMEOUT).until(() -> !stillClosing.isDone());
    } finally {
      release.complete(null);
      closing.get(TIMEOUT.toSeconds(), SECONDS);
    }

    softly.then(harness.archivedCount(List.of(id))).isEqualTo(1);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_cancelRunningDeliveries_whenShutdownTimeoutElapses() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var entered = new CompletableFuture<Void>();
    final var interrupted = new CompletableFuture<Void>();
    final var worker =
        harness.newWorker(
            store,
            new OutboxBackoff(Duration.ofSeconds(1), Duration.ofSeconds(1)),
            Duration.ofMillis(200),
            harness.handler(event -> {
              entered.complete(null);
              try {
                new CompletableFuture<Void>().get();
              } catch (final InterruptedException | ExecutionException failure) {
                interrupted.complete(null);
                throw new IllegalStateException(failure);
              }
            }));
    worker.trigger();
    entered.get(TIMEOUT.toSeconds(), SECONDS);

    worker.close();

    interrupted.get(TIMEOUT.toSeconds(), SECONDS);
    softly.then(harness.pendingCount(List.of(id))).isEqualTo(1);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_cancelBlockedSelection_whenShutdownTimeoutElapses() {
    final var selecting = new CompletableFuture<Void>();
    final var interrupted = new CompletableFuture<Void>();
    final var blockedStore = mock(OutboxEventStore.class, delegatesTo(store));
    doAnswer(
            invocation -> {
              selecting.complete(null);
              try {
                new CompletableFuture<Void>().get();
              } catch (final InterruptedException | ExecutionException _) {
                interrupted.complete(null);
              }
              return List.of();
            })
        .when(blockedStore)
        .findDispatchable(any(), anyInt());
    final var worker =
        harness.newWorker(
            blockedStore,
            new OutboxBackoff(Duration.ofSeconds(1), Duration.ofSeconds(1)),
            Duration.ofMillis(200));
    worker.trigger();
    selecting.get(TIMEOUT.toSeconds(), SECONDS);

    worker.close();

    interrupted.get(TIMEOUT.toSeconds(), SECONDS);
    then(interrupted).isCompleted();
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_deliverEventsOfRunningSelection_whenWorkerIsClosed() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var selecting = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    final var slowStore = mock(OutboxEventStore.class, delegatesTo(store));
    doAnswer(
            invocation -> {
              selecting.complete(null);
              release.join();
              return store.findDispatchable(invocation.getArgument(0), invocation.getArgument(1));
            })
        .when(slowStore)
        .findDispatchable(any(), anyInt());
    final var worker = harness.newWorker(slowStore, Duration.ofSeconds(1), harness.handler());
    CompletableFuture<Void> closing = CompletableFuture.completedFuture(null);
    try {
      worker.trigger();
      selecting.get(TIMEOUT.toSeconds(), SECONDS);

      closing = CompletableFuture.runAsync(worker::close);

      final var stillClosing = closing;
      await().during(Duration.ofMillis(300)).atMost(TIMEOUT).until(() -> !stillClosing.isDone());
    } finally {
      release.complete(null);
      closing.get(TIMEOUT.toSeconds(), SECONDS);
    }

    softly.then(harness.archivedCount(List.of(id))).isEqualTo(1);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_leaveOverflowInDatabase_whenRunningAndQueuedWorkAreSaturated() {
    final var ids = IntStream.range(0, 30).mapToObj(index -> harness.newAggregateId()).toList();
    ids.forEach(id -> harness.publish(id, 0));
    final var running = new AtomicInteger();
    final var release = new CompletableFuture<Void>();
    final var countingStore = mock(OutboxEventStore.class, delegatesTo(store));
    final var worker =
        harness.newWorker(
            countingStore,
            Duration.ofSeconds(1),
            harness.handler(event -> {
              running.incrementAndGet();
              release.join();
            }));
    final var drainingWorker = harness.newWorker(harness.handler());
    try {
      worker.trigger();
      await().atMost(TIMEOUT).until(() -> running.get() == OutboxTestHarness.CONCURRENCY);
      IntStream.rangeClosed(2, 4)
          .forEach(selection -> {
            drainingWorker.processBatch();
            worker.trigger();
            verify(countingStore, timeout(TIMEOUT.toMillis()).atLeast(selection))
                .findDispatchable(any(), anyInt());
          });
    } finally {
      release.complete(null);
    }
    final var previous = new AtomicLong(-1);
    await()
        .pollInterval(Duration.ofMillis(300))
        .atMost(TIMEOUT)
        .until(() -> {
          final var current = findHeadCalls(countingStore);
          return current == previous.getAndSet(current);
        });

    then(findHeadCalls(countingStore))
        .isLessThanOrEqualTo(2L * OutboxTestHarness.CONCURRENCY + OutboxTestHarness.BATCH_SIZE);
  }
}
