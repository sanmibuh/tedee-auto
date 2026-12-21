package org.sanmibuh.ddd.adapter.outbox;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.BDDAssertions.catchThrowable;
import static org.awaitility.Awaitility.await;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.h2.api.Trigger;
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
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@TestPropertySource(
    properties = "spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 30000")
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreArchiveRaceTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(5);
  private static final Duration MIN_OVERLAP = Duration.ofMillis(100);
  private static final ConcurrentHashMap<UUID, Integer> TRIGGER_DELETIONS =
      new ConcurrentHashMap<>();
  private static final ConcurrentHashMap<UUID, ArchivePause> ARCHIVE_PAUSES =
      new ConcurrentHashMap<>();

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;
  @InjectSoftAssertions BDDSoftAssertions softly;

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_rollbackArchive_whenPendingEventDisappearsAfterCopy() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var aggregateId = UUID.randomUUID().toString();
    final var triggerName = "archive_race_" + UUID.randomUUID().toString().replace("-", "");
    final var transaction = new TransactionTemplate(transactionManager);
    jdbcTemplate.execute(
        "CREATE TRIGGER %s AFTER INSERT ON outbox_archive FOR EACH ROW CALL \"%s\""
            .formatted(triggerName, DeletePendingTrigger.class.getName()));
    TRIGGER_DELETIONS.put(event.id(), 0);

    try {
      transaction.executeWithoutResult(
          status -> sut.append("StubAggregate", aggregateId, List.of(event)));

      softly
          .thenThrownBy(() -> transaction.executeWithoutResult(status -> sut.archive(event.id())))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining(event.id().toString());

      softly.then(TRIGGER_DELETIONS.get(event.id())).isEqualTo(1);
      final var actual =
          jdbcTemplate.queryForList(
              """
              SELECT 'pending' FROM outbox_pending WHERE event_id = ?
              UNION ALL
              SELECT 'archive' FROM outbox_archive WHERE event_id = ?
              """,
              String.class,
              event.id(),
              event.id());
      softly.then(actual).containsExactly("pending");
    } finally {
      TRIGGER_DELETIONS.remove(event.id());
      jdbcTemplate.execute("DROP TRIGGER " + triggerName);
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE event_id = ?", event.id());
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE event_id = ?", event.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  @Test
  @SneakyThrows
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_rejectAttempt_whenArchiveHasCopiedPendingEvent() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var aggregateId = UUID.randomUUID().toString();
    final var triggerName = "archive_pause_" + UUID.randomUUID().toString().replace("-", "");
    final var pause = new ArchivePause(new CompletableFuture<>(), new CompletableFuture<>());
    final var attemptSession = new CompletableFuture<Integer>();
    final var transaction = new TransactionTemplate(transactionManager);
    jdbcTemplate.execute(
        "CREATE TRIGGER %s AFTER INSERT ON outbox_archive FOR EACH ROW CALL \"%s\""
            .formatted(triggerName, PauseArchiveTrigger.class.getName()));
    ARCHIVE_PAUSES.put(event.id(), pause);

    try {
      transaction.executeWithoutResult(
          status -> sut.append("StubAggregate", aggregateId, List.of(event)));

      try (final var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        try {
          final var archive =
              CompletableFuture.runAsync(
                  () -> transaction.executeWithoutResult(status -> sut.archive(event.id())),
                  executor);
          pause.copied().get(TIMEOUT.toSeconds(), SECONDS);
          final var attempt =
              CompletableFuture.runAsync(
                  () ->
                      transaction.executeWithoutResult(status -> {
                        attemptSession.complete(
                            jdbcTemplate
                                .queryForList("CALL SESSION_ID()", Integer.class)
                                .getFirst());
                        sut.recordAttempt(event.id(), Instant.parse("2026-12-20T12:34:56Z"));
                      }),
                  executor);
          final var sessionId = attemptSession.get(TIMEOUT.toSeconds(), SECONDS);
          await()
              .atMost(TIMEOUT)
              .until(() ->
                  attempt.isDone()
                      || !jdbcTemplate
                          .queryForList(
                              """
                              SELECT SESSION_ID FROM INFORMATION_SCHEMA.SESSIONS
                              WHERE SESSION_ID = ? AND EXECUTING_STATEMENT IS NOT NULL
                                AND EXECUTING_STATEMENT_START <= DATEADD('MILLISECOND', ?, CURRENT_TIMESTAMP)
                              """,
                              Integer.class,
                              sessionId,
                              -MIN_OVERLAP.toMillis())
                          .isEmpty());
          softly.then(attempt.isDone()).isFalse();
          pause.release().complete(null);
          archive.get(TIMEOUT.toSeconds(), SECONDS);
          final var actual = catchThrowable(() -> attempt.get(TIMEOUT.toSeconds(), SECONDS));
          softly
              .then(actual)
              .isInstanceOf(ExecutionException.class)
              .hasCauseInstanceOf(IllegalStateException.class);
          softly
              .then(
                  jdbcTemplate.queryForList(
                      "SELECT attempt_count FROM outbox_archive WHERE event_id = ?",
                      Integer.class,
                      event.id()))
              .containsExactly(0);
        } finally {
          pause.release().complete(null);
        }
      }
    } finally {
      ARCHIVE_PAUSES.remove(event.id());
      jdbcTemplate.execute("DROP TRIGGER " + triggerName);
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE event_id = ?", event.id());
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE event_id = ?", event.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  public static final class DeletePendingTrigger implements Trigger {

    @Override
    @SneakyThrows
    public void fire(final Connection connection, final Object[] oldRow, final Object[] newRow) {
      final var eventId = (UUID) newRow[0];
      if (TRIGGER_DELETIONS.containsKey(eventId)) {
        try (final var statement =
            connection.prepareStatement("DELETE FROM outbox_pending WHERE event_id = ?")) {
          statement.setObject(1, eventId);
          TRIGGER_DELETIONS.put(eventId, statement.executeUpdate());
        }
      }
    }
  }

  public static final class PauseArchiveTrigger implements Trigger {

    @Override
    @SneakyThrows
    public void fire(final Connection connection, final Object[] oldRow, final Object[] newRow) {
      final var pause = ARCHIVE_PAUSES.get((UUID) newRow[0]);
      if (pause != null) {
        pause.copied().complete(null);
        pause.release().get(TIMEOUT.multipliedBy(3).toSeconds(), SECONDS);
      }
    }
  }

  record ArchivePause(CompletableFuture<Void> copied, CompletableFuture<Void> release) {}
}
