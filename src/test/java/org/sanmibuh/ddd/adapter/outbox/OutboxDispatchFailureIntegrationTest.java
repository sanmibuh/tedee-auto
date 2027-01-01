package org.sanmibuh.ddd.adapter.outbox;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.awaitility.Awaitility.await;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.sanmibuh.ddd.adapter.outbox.OutboxTestHarness.TIMEOUT;

import com.mickaelb.api.AssertHibernateSQLCount;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import lombok.SneakyThrows;
import nl.altindag.log.LogCaptor;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@TestPropertySource(
    properties = "spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000")
@Import(JdbcOutboxEventStore.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxDispatchFailureIntegrationTest {

  private static final Duration RETRY_DELAY = Duration.ofMillis(200);

  @InjectSoftAssertions BDDSoftAssertions softly;
  @Autowired OutboxEventStore store;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired DataSource dataSource;
  @Autowired PlatformTransactionManager transactionManager;

  private OutboxTestHarness harness;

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
  void should_retryWholeEventAfterBackoffAndBlockLaterEvents_whenOneHandlerFails() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);
    final var worker = harness.newWorker(store, RETRY_DELAY, harness.handler(), new FailsOnce());

    worker.processBatch();
    final var afterFirstPass = harness.sequencesOf(id);
    final var pendingAfterFirstPass = harness.pendingCount(List.of(id));
    harness.drainConcurrently(List.of(id), List.of(worker));

    softly.then(afterFirstPass).containsExactly(0);
    softly.then(pendingAfterFirstPass).isEqualTo(2);
    softly.then(harness.sequencesOf(id)).containsExactly(0, 0, 1);
  }

  @Test
  @AssertHibernateSQLCount
  void should_redeliverEvent_whenArchivingFailsAfterHandlersSucceeded() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var failNext = new AtomicBoolean(true);
    final var flakyStore = mock(OutboxEventStore.class, delegatesTo(store));
    doAnswer(
            invocation -> {
              if (failNext.getAndSet(false)) {
                throw new DataAccessResourceFailureException("archive failed");
              }
              store.archive(invocation.getArgument(0));
              return null;
            })
        .when(flakyStore)
        .archive(any());
    final var worker = harness.newWorker(flakyStore, RETRY_DELAY, harness.handler());

    harness.drainConcurrently(List.of(id), List.of(worker));

    softly.then(harness.sequencesOf(id)).containsExactly(0, 0);
    softly.then(harness.archivedCount(List.of(id))).isEqualTo(1);
  }

  @Test
  @AssertHibernateSQLCount
  void should_retryImmediately_whenRecordingTheFailureAlsoFails() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var flakyStore = mock(OutboxEventStore.class, delegatesTo(store));
    doAnswer(
            invocation -> {
              throw new DataAccessResourceFailureException("connection lost");
            })
        .when(flakyStore)
        .recordFailure(any(), any(), any());
    final var worker =
        harness.newWorker(flakyStore, RETRY_DELAY, harness.handler(), new FailsOnce());

    worker.processBatch();
    final var pendingAfterLostFailure = harness.pendingCount(List.of(id));
    final var healthyWorker = harness.newWorker(harness.handler());

    healthyWorker.processBatch();

    softly.then(pendingAfterLostFailure).isEqualTo(1);
    softly.then(harness.archivedCount(List.of(id))).isEqualTo(1);
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_notRepeatEvent_whenAnotherWorkerRunsWhileHandlerIsRunning() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);
    final var entered = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    final var handler =
        harness.handler(event -> {
          if (!entered.isDone()) {
            entered.complete(null);
            release.join();
          }
        });
    final var firstWorker = harness.newWorker(store, RETRY_DELAY, handler);
    final var takeoverWorker = harness.newWorker(store, RETRY_DELAY, handler);
    final var running = CompletableFuture.runAsync(firstWorker::processBatch);
    try {
      entered.get(TIMEOUT.toSeconds(), SECONDS);
      takeoverWorker.processBatch();
      final var deliveredWhileRunning = harness.sequencesOf(id);
      final var pendingWhileRunning = harness.pendingCount(List.of(id));
      release.complete(null);
      running.get(TIMEOUT.toSeconds(), SECONDS);

      softly.then(deliveredWhileRunning).containsExactly(0);
      softly.then(pendingWhileRunning).isEqualTo(2);
      softly.then(harness.sequencesOf(id)).containsExactly(0, 1);
      softly.then(harness.pendingCount(List.of(id))).isZero();
    } finally {
      release.complete(null);
      running.get(TIMEOUT.toSeconds(), SECONDS);
    }
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_rollbackAndRecoverWithCompetingWorker_whenConnectionIsLostInsideHandler() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);
    final var sessionId = new CompletableFuture<Integer>();
    final var release = new CompletableFuture<Void>();
    final var firstAttempt = new AtomicBoolean(true);
    final var handler =
        harness.handler(event -> {
          if (firstAttempt.getAndSet(false)) {
            sessionId.complete(jdbcTemplate.queryForObject("SELECT SESSION_ID()", Integer.class));
            release.join();
          }
        });
    final var firstWorker = harness.newWorker(store, RETRY_DELAY, handler);
    final var competingWorker = harness.newWorker(store, RETRY_DELAY, handler);
    final var pool = dataSource.unwrap(HikariDataSource.class);
    try (final var _ =
        DriverManager.getConnection(pool.getJdbcUrl(), pool.getUsername(), pool.getPassword())) {
      final var running = CompletableFuture.runAsync(firstWorker::processBatch);
      try {
        jdbcTemplate.update("CALL ABORT_SESSION(?)", sessionId.get(TIMEOUT.toSeconds(), SECONDS));
        pool.getHikariPoolMXBean().softEvictConnections();
      } finally {
        release.complete(null);
        running.get(TIMEOUT.toSeconds(), SECONDS);
      }
      final var archivedAfterLoss = harness.archivedCount(List.of(id));

      harness.drainConcurrently(List.of(id), List.of(competingWorker));

      softly.then(archivedAfterLoss).isZero();
      softly.then(harness.archivedCount(List.of(id))).isEqualTo(2);
      softly.then(harness.archivedAttemptCountsOf(id)).containsExactly(2, 1);
    }
  }

  @Test
  @AssertHibernateSQLCount
  void should_recordFailureAndKeepEventPending_whenHandlerThrowsAnError() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var head = store.findHead("StubAggregate", id, Instant.now()).orElseThrow();
    final var dispatcher =
        harness.newDispatcher(
            store,
            new OutboxBackoff(RETRY_DELAY, RETRY_DELAY),
            harness.handler(event -> {
              throw new AssertionError("handler assertion failed");
            }));

    dispatcher.dispatch(head);

    softly.then(harness.pendingCount(List.of(id))).isEqualTo(1);
    softly.then(harness.lastErrorOf(id)).contains("handler assertion failed");
    softly.then(harness.retryDelayOf(id)).isEqualTo(RETRY_DELAY);
  }

  @Test
  @AssertHibernateSQLCount
  void should_propagateWithoutRecordingFailure_whenHandlerThrowsFatalVirtualMachineError() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var head = store.findHead("StubAggregate", id, Instant.now()).orElseThrow();
    final var dispatcher =
        harness.newDispatcher(
            store,
            new OutboxBackoff(RETRY_DELAY, RETRY_DELAY),
            harness.handler(event -> {
              throw new OutOfMemoryError("fatal");
            }));

    thenThrownBy(() -> dispatcher.dispatch(head)).isInstanceOf(OutOfMemoryError.class);

    softly.then(harness.pendingCount(List.of(id))).isEqualTo(1);
    softly.then(harness.lastErrorOf(id)).isNull();
  }

  @Test
  @AssertHibernateSQLCount
  void should_notFail_whenEventIsArchivedBeforeItsFailureIsRecorded() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var head = store.findHead("StubAggregate", id, Instant.now()).orElseThrow();
    final var racingStore = racingStore(() -> archiveInAnotherTransaction(head.id()));
    final var dispatcher =
        harness.newDispatcher(
            racingStore, new OutboxBackoff(RETRY_DELAY, RETRY_DELAY), new FailsOnce());

    dispatcher.dispatch(head);

    softly.then(harness.archivedCount(List.of(id))).isEqualTo(1);
    softly.then(harness.pendingCount(List.of(id))).isZero();
  }

  @Test
  @AssertHibernateSQLCount
  void should_backOffFromCurrentAttempts_whenAnotherWorkerFailedTheEventMeanwhile() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var head = store.findHead("StubAggregate", id, Instant.now()).orElseThrow();
    final var racingStore =
        racingStore(() ->
            IntStream.range(0, 3).forEach(attempt -> recordAttemptInAnotherTransaction(head.id())));
    final var dispatcher =
        harness.newDispatcher(
            racingStore,
            new OutboxBackoff(Duration.ofSeconds(1), Duration.ofMinutes(1)),
            new FailsOnce());

    dispatcher.dispatch(head);

    then(harness.retryDelayOf(id)).isEqualTo(Duration.ofSeconds(8));
  }

  private OutboxEventStore racingStore(final Runnable competitor) {
    final var racingStore = mock(OutboxEventStore.class, delegatesTo(store));
    doAnswer(
            invocation -> {
              competitor.run();
              return store.lockPendingAttemptCount(invocation.getArgument(0));
            })
        .when(racingStore)
        .lockPendingAttemptCount(any());
    return racingStore;
  }

  private void archiveInAnotherTransaction(final UUID eventId) {
    inAnotherTransaction().executeWithoutResult(status -> store.archive(eventId));
  }

  private void recordAttemptInAnotherTransaction(final UUID eventId) {
    inAnotherTransaction()
        .executeWithoutResult(status -> store.recordAttempt(eventId, Instant.now()));
  }

  private TransactionTemplate inAnotherTransaction() {
    final var template = new TransactionTemplate(transactionManager);
    template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    return template;
  }

  @Test
  @AssertHibernateSQLCount
  void should_notInvokeHandlers_whenDispatchingAnAlreadyDeliveredEvent() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);
    final var stale = store.findHead("StubAggregate", id, Instant.now()).orElseThrow();
    harness.drainConcurrently(List.of(id), List.of(harness.newWorker(harness.handler())));
    final var staleDispatcher =
        harness.newDispatcher(
            store, new OutboxBackoff(RETRY_DELAY, RETRY_DELAY), harness.handler());

    staleDispatcher.dispatch(stale);

    softly.then(harness.sequencesOf(id)).containsExactly(0, 1);
    softly.then(harness.archivedCount(List.of(id))).isEqualTo(2);
  }

  @Test
  @AssertHibernateSQLCount
  void should_growRetryDelayUpToMaximum_whenEventKeepsFailing() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var worker =
        harness.newWorker(
            store,
            new OutboxBackoff(Duration.ofMillis(100), Duration.ofMillis(250)),
            new AlwaysFails());
    final var delays = new ArrayList<Duration>();

    for (var attempt = 1; attempt <= 3; attempt++) {
      final var expectedAttempts = attempt;
      await()
          .atMost(TIMEOUT)
          .until(() -> {
            worker.processBatch();
            return harness.attemptCountOf(id) == expectedAttempts;
          });
      delays.add(harness.retryDelayOf(id));
    }

    softly
        .then(delays)
        .containsExactly(Duration.ofMillis(100), Duration.ofMillis(200), Duration.ofMillis(250));
  }

  @Test
  @AssertHibernateSQLCount
  void should_attemptFailingEventOnlyOncePerPass_whenBackoffAlreadyElapsed() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var worker =
        harness.newWorker(store, Duration.ofNanos(1), harness.handler(), new AlwaysFails());

    worker.processBatch();

    softly.then(harness.sequencesOf(id)).containsExactly(0);
    softly.then(harness.attemptCountOf(id)).isEqualTo(1);
  }

  @Test
  @AssertHibernateSQLCount
  void should_keepEventPendingAndAlert_whenNoHandlerIsRegistered() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);
    final var worker = harness.newWorker(store, RETRY_DELAY);

    try (final var logCaptor = LogCaptor.forClass(OutboxDispatcher.class)) {
      worker.processBatch();

      softly.then(logCaptor.getErrorLogs()).singleElement(STRING).contains("StubEvent");
    }
    softly.then(harness.pendingCount(List.of(id))).isEqualTo(2);
    softly.then(harness.attemptCountOf(id)).isEqualTo(1);
    softly.then(harness.lastErrorOf(id)).contains("MissingEventHandlerException");
  }

  @Test
  @AssertHibernateSQLCount
  void should_keepEventPendingAndAlert_whenEventTypeIsUnknown() {
    final var id = harness.newAggregateId();
    harness.publishUnknownType(id);
    final var worker = harness.newWorker(store, RETRY_DELAY, harness.handler());

    try (final var logCaptor = LogCaptor.forClass(OutboxDispatcher.class)) {
      worker.processBatch();

      softly.then(logCaptor.getErrorLogs()).singleElement(STRING).contains("Stub.Unknown");
    }
    softly.then(harness.pendingCount(List.of(id))).isEqualTo(1);
    softly.then(harness.lastErrorOf(id)).contains("UnknownEventTypeException");
  }

  @Test
  @AssertHibernateSQLCount
  void should_logWarningWithStackTraceAndRecordFailure_whenHandlerFails() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var worker = harness.newWorker(store, RETRY_DELAY, harness.handler(), new FailsOnce());

    try (final var logCaptor = LogCaptor.forClass(OutboxDispatcher.class)) {
      worker.processBatch();

      softly
          .then(logCaptor.getLogEvents())
          .singleElement()
          .satisfies(logEvent -> {
            then(logEvent.getLevel()).isEqualTo("WARN");
            then(logEvent.getThrowable()).get().isInstanceOf(IllegalStateException.class);
          });
    }
    softly.then(harness.attemptCountOf(id)).isEqualTo(1);
    softly.then(harness.lastErrorOf(id)).contains("handler failed");
  }

  @Test
  @AssertHibernateSQLCount
  void should_logErrorAndProgressOtherAggregates_whenLookingUpAnAggregateFails() {
    final var brokenId = harness.newAggregateId();
    final var healthyId = harness.newAggregateId();
    harness.publish(brokenId, 0);
    harness.publish(healthyId, 0);
    final var flakyStore = mock(OutboxEventStore.class, delegatesTo(store));
    doAnswer(
            invocation -> {
              if (brokenId.equals(invocation.getArgument(1))) {
                throw new DataAccessResourceFailureException("connection lost");
              }
              return store.findHead(
                  invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2));
            })
        .when(flakyStore)
        .findHead(any(), any(), any());
    final var worker = harness.newWorker(flakyStore, RETRY_DELAY, harness.handler());

    try (final var logCaptor = LogCaptor.forClass(OutboxWorker.class)) {
      worker.processBatch();

      softly
          .then(logCaptor.getErrorLogs())
          .singleElement(STRING)
          .contains("StubAggregate")
          .contains(brokenId);
    }
    softly.then(harness.archivedCount(List.of(healthyId))).isEqualTo(1);
    softly.then(harness.pendingCount(List.of(brokenId))).isEqualTo(1);
  }

  private static final class AlwaysFails
      implements DomainEventHandler<OutboxTestHarness.StubEventOccurred> {

    @Override
    public void handle(final OutboxTestHarness.StubEventOccurred event) {
      throw new IllegalStateException("handler failed");
    }
  }

  private static final class FailsOnce
      implements DomainEventHandler<OutboxTestHarness.StubEventOccurred> {

    private final AtomicInteger calls = new AtomicInteger();

    @Override
    public void handle(final OutboxTestHarness.StubEventOccurred event) {
      if (calls.getAndIncrement() == 0) {
        throw new IllegalStateException("handler failed");
      }
    }
  }
}
