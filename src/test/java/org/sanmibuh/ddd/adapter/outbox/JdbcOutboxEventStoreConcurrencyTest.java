package org.sanmibuh.ddd.adapter.outbox;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.await;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
    properties = "spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000")
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreConcurrencyTest {

  private static final String AGGREGATE_TYPE = "StubAggregate";
  private static final Duration TIMEOUT = Duration.ofSeconds(5);
  private static final Duration MIN_OVERLAP = Duration.ofMillis(100);

  @InjectSoftAssertions BDDSoftAssertions softly;
  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;

  @ParameterizedTest
  @CsvSource({"false, false", "false, true", "true, false", "true, true"})
  @SneakyThrows
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_preservePositions_whenEarlierTransactionPublishesSecond(
      final boolean existingSequence, final boolean rollbackFirst) {
    final var previous =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Previous",
            """
            {"value": 0}
            """);
    final var first =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.First",
            """
            {"value": 1}
            """);
    final var second =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Second",
            """
            {"value": 2}
            """);
    final var firstBatch =
        List.of(
            first, new EventEnvelope(UUID.randomUUID(), "StubEvent.FirstNext", first.payload()));
    final var secondBatch =
        List.of(
            second, new EventEnvelope(UUID.randomUUID(), "StubEvent.SecondNext", second.payload()));
    final var aggregateId = UUID.randomUUID().toString();
    final var firstAppended = new CompletableFuture<Void>();
    final var releaseFirst = new CompletableFuture<Void>();
    final var secondStarted = new CompletableFuture<Integer>();

    try {
      if (existingSequence) {
        new TransactionTemplate(transactionManager)
            .executeWithoutResult(
                status -> sut.append(AGGREGATE_TYPE, aggregateId, List.of(previous)));
      }
      try (final var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        try {
          final var secondTransaction =
              CompletableFuture.runAsync(
                  () ->
                      new TransactionTemplate(transactionManager)
                          .executeWithoutResult(status -> {
                            secondStarted.complete(
                                jdbcTemplate
                                    .queryForList("CALL SESSION_ID()", Integer.class)
                                    .getFirst());
                            firstAppended.join();
                            sut.append(AGGREGATE_TYPE, aggregateId, secondBatch);
                          }),
                  executor);
          final var secondSessionId = secondStarted.get(TIMEOUT.toSeconds(), SECONDS);
          final var firstTransaction =
              CompletableFuture.runAsync(
                  () ->
                      new TransactionTemplate(transactionManager)
                          .executeWithoutResult(status -> {
                            sut.append(AGGREGATE_TYPE, aggregateId, firstBatch);
                            firstAppended.complete(null);
                            releaseFirst.join();
                            if (rollbackFirst) {
                              status.setRollbackOnly();
                            }
                          }),
                  executor);
          firstAppended.get(TIMEOUT.toSeconds(), SECONDS);

          await()
              .atMost(TIMEOUT)
              .until(() ->
                  secondTransaction.isDone()
                      || !jdbcTemplate
                          .queryForList(
                              """
                              SELECT SESSION_ID FROM INFORMATION_SCHEMA.SESSIONS
                              WHERE SESSION_ID = ? AND EXECUTING_STATEMENT IS NOT NULL
                                AND EXECUTING_STATEMENT_START <= DATEADD('MILLISECOND', ?, CURRENT_TIMESTAMP)
                              """,
                              Integer.class,
                              secondSessionId,
                              -MIN_OVERLAP.toMillis())
                          .isEmpty());
          softly.then(secondTransaction.isDone()).isFalse();
          releaseFirst.complete(null);
          firstTransaction.get(TIMEOUT.toSeconds(), SECONDS);
          secondTransaction.get(TIMEOUT.toSeconds(), SECONDS);
        } finally {
          releaseFirst.complete(null);
          firstAppended.completeExceptionally(
              new IllegalStateException("First publication did not complete"));
        }
      }

      final var actual =
          jdbcTemplate.query(
              """
              SELECT event_id, aggregate_position FROM outbox_pending
              WHERE aggregate_type = ? AND aggregate_id = ? ORDER BY aggregate_position
              """,
              (row, rowNumber) ->
                  new PositionedEvent(
                      row.getObject("event_id", UUID.class), row.getLong("aggregate_position")),
              AGGREGATE_TYPE,
              aggregateId);
      final var expected = new ArrayList<PositionedEvent>();
      if (existingSequence) {
        expected.add(new PositionedEvent(previous.id(), 1));
      }
      if (!rollbackFirst) {
        firstBatch.forEach(
            event -> expected.add(new PositionedEvent(event.id(), expected.size() + 1)));
      }
      secondBatch.forEach(
          event -> expected.add(new PositionedEvent(event.id(), expected.size() + 1)));
      softly.then(actual).isEqualTo(expected);
    } finally {
      jdbcTemplate.update(
          "DELETE FROM outbox_pending WHERE aggregate_type = ? AND aggregate_id = ?",
          AGGREGATE_TYPE,
          aggregateId);
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          AGGREGATE_TYPE,
          aggregateId);
    }
  }

  record PositionedEvent(UUID id, long position) {}
}
