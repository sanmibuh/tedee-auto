package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.sanmibuh.ddd.adapter.outbox.OutboxTestHarness.TIMEOUT;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import lombok.SneakyThrows;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import org.springframework.transaction.support.TransactionTemplate;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@TestPropertySource(
    properties = "spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000")
@Import(JdbcOutboxEventStore.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcOutboxEventStoreHeadLockTest {

  private static final Instant NOW = Instant.parse("2026-12-20T12:34:56Z");

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;

  private OutboxTestHarness harness;

  @BeforeEach
  void setUp() {
    harness = new OutboxTestHarness(sut, jdbcTemplate, transactionManager);
  }

  @AfterEach
  void cleanUp() {
    harness.cleanUp();
  }

  @Test
  @AssertHibernateSQLCount
  void should_lockEvent_whenItIsTheEligibleHead() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);

    final var actual = lockInTransaction(headOf(id).id());

    then(actual).isTrue();
  }

  @Test
  @AssertHibernateSQLCount
  void should_notLockEvent_whenEarlierEventIsStillPending() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0, 1);
    final var second =
        jdbcTemplate.queryForList(
            "SELECT event_id FROM outbox_pending WHERE aggregate_id = ? AND aggregate_position = 2",
            UUID.class,
            id);

    final var actual = lockInTransaction(second.getFirst());

    then(actual).isFalse();
  }

  @Test
  @AssertHibernateSQLCount
  void should_notLockEvent_whenItDoesNotExist() {
    final var actual = lockInTransaction(UUID.randomUUID());

    then(actual).isFalse();
  }

  @Test
  @AssertHibernateSQLCount
  void should_notLockEvent_whenItIsInBackoff() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var head = headOf(id);
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status ->
            sut.recordFailure(head.id(), NOW.plusSeconds(60), new IllegalStateException("failed")));

    final var actual = lockInTransaction(head.id());

    then(actual).isFalse();
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_notWaitAndNotLock_whenAnotherTransactionHoldsTheLock() {
    final var id = harness.newAggregateId();
    harness.publish(id, 0);
    final var head = headOf(id);
    final var locked = new CompletableFuture<Boolean>();
    final var release = new CompletableFuture<Void>();
    final var holder =
        CompletableFuture.runAsync(() ->
            new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                  locked.complete(sut.lockHead(head.id(), NOW));
                  release.join();
                }));
    try {
      final var holderLocked = locked.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

      final var actual = lockInTransaction(head.id());

      then(holderLocked).isTrue();
      then(actual).isFalse();
    } finally {
      release.complete(null);
      holder.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
    }
  }

  @Test
  @SneakyThrows
  @AssertHibernateSQLCount
  void should_returnIndependentAggregate_whenEarlierHeadsAreLocked() {
    final var lockedIds =
        IntStream.range(0, 3).mapToObj(index -> harness.newAggregateId()).toList();
    lockedIds.forEach(id -> harness.publish(id, 0));
    final var healthyId = harness.newAggregateId();
    harness.publish(healthyId, 0);
    final var locked = new CompletableFuture<Void>();
    final var release = new CompletableFuture<Void>();
    final var holder =
        CompletableFuture.runAsync(() ->
            new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                  lockedIds.forEach(id -> sut.lockHead(headOf(id).id(), NOW));
                  locked.complete(null);
                  release.join();
                }));
    try {
      locked.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

      final var actual = sut.findDispatchable(NOW, lockedIds.size());

      then(actual).extracting(PendingEvent::aggregateId).contains(healthyId);
    } finally {
      release.complete(null);
      holder.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
    }
  }

  private PendingEvent headOf(final String aggregateId) {
    return sut.findHead("StubAggregate", aggregateId, NOW).orElseThrow();
  }

  private boolean lockInTransaction(final UUID eventId) {
    return Boolean.TRUE.equals(
        new TransactionTemplate(transactionManager).execute(status -> sut.lockHead(eventId, NOW)));
  }
}
