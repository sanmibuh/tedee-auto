package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreAttemptTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;
  @InjectSoftAssertions BDDSoftAssertions softly;

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_rejectAttemptUpdates_whenNoTransactionIsActive(final boolean recordFailure) {
    final var eventId = UUID.randomUUID();
    final var timestamp = Instant.parse("2026-12-20T12:34:56Z");

    thenThrownBy(
            () -> {
              if (recordFailure) {
                sut.recordFailure(eventId, timestamp, new IllegalStateException("handler failed"));
              } else {
                sut.recordAttempt(eventId, timestamp);
              }
            })
        .isInstanceOf(IllegalTransactionStateException.class)
        .hasMessageContaining("transaction");
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2})
  @AssertHibernateSQLCount
  void should_recordAttempts_whenPendingEventIsAttempted(final int attemptCount) {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var attemptedAt = Instant.parse("2026-12-20T12:34:56Z");
    final var expected =
        new AttemptMetadata(attemptCount, attemptedAt.plusSeconds(attemptCount - 1));
    sut.append("StubAggregate", "42", List.of(event));

    for (var index = 0; index < attemptCount; index++) {
      sut.recordAttempt(event.id(), attemptedAt.plusSeconds(index));
    }

    final var actual = attemptMetadata(event.id());
    then(actual).containsExactly(expected);
  }

  @Test
  @AssertHibernateSQLCount
  void should_returnCurrentAttemptCount_whenLockingPendingEvent() {
    final var event = new EventEnvelope(UUID.randomUUID(), "StubEvent.Occurred", "{}");
    sut.append("StubAggregate", "42", List.of(event));
    sut.recordAttempt(event.id(), Instant.parse("2026-12-20T12:34:56Z"));
    sut.recordAttempt(event.id(), Instant.parse("2026-12-20T12:34:57Z"));

    final var actual = sut.lockPendingAttemptCount(event.id());

    then(actual).hasValue(2);
  }

  @Test
  @AssertHibernateSQLCount
  void should_returnNothing_whenLockingAnEventThatIsNotPending() {
    final var actual = sut.lockPendingAttemptCount(UUID.randomUUID());

    then(actual).isEmpty();
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_restoreAttemptMetadata_whenTransactionRollsBack() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var aggregateId = UUID.randomUUID().toString();
    final var firstAttemptAt = Instant.parse("2026-12-20T12:34:56Z");
    final var secondAttemptAt = firstAttemptAt.plusSeconds(1);
    final var transaction = new TransactionTemplate(transactionManager);

    try {
      transaction.executeWithoutResult(status -> {
        sut.append("StubAggregate", aggregateId, List.of(event));
        sut.recordAttempt(event.id(), firstAttemptAt);
      });

      transaction.executeWithoutResult(status -> {
        sut.recordAttempt(event.id(), secondAttemptAt);
        softly
            .then(attemptMetadata(event.id()))
            .containsExactly(new AttemptMetadata(2, secondAttemptAt));
        status.setRollbackOnly();
      });

      final var actual = attemptMetadata(event.id());
      final var expected = new AttemptMetadata(1, firstAttemptAt);
      softly.then(actual).containsExactly(expected);
    } finally {
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE event_id = ?", event.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  private List<AttemptMetadata> attemptMetadata(final UUID eventId) {
    return jdbcTemplate.query(
        "SELECT attempt_count, last_attempt_at FROM outbox_pending WHERE event_id = ?",
        (row, rowNumber) ->
            new AttemptMetadata(
                row.getInt("attempt_count"),
                row.getObject("last_attempt_at", OffsetDateTime.class).toInstant()),
        eventId);
  }

  record AttemptMetadata(int count, Instant lastAttemptAt) {}
}
