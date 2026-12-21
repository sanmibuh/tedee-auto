package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreFailureTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;
  @InjectSoftAssertions BDDSoftAssertions softly;

  @Test
  @AssertHibernateSQLCount
  void should_recordSafeFailure_whenAttemptFails() {
    final var event = stubEvent();
    final var attemptedAt = Instant.parse("2026-12-20T12:34:56Z");
    final var nextAttemptAt = attemptedAt.plusSeconds(60);
    final var failure =
        new IllegalStateException(
            "handler unavailable", new IllegalArgumentException("connection failed"));
    final var expected =
        new FailureMetadata(
            1,
            attemptedAt,
            nextAttemptAt,
            IllegalStateException.class.getName() + ": handler unavailable");
    sut.append("StubAggregate", "42", List.of(event));
    sut.recordAttempt(event.id(), attemptedAt);

    sut.recordFailure(event.id(), nextAttemptAt, failure);

    final var actual = failureMetadata(event.id());
    then(actual).containsExactly(expected);
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_restoreFailureMetadata_whenTransactionRollsBack() {
    final var event = stubEvent();
    final var aggregateId = UUID.randomUUID().toString();
    final var firstAttemptAt = Instant.parse("2026-12-20T12:34:56Z");
    final var firstRetryAt = firstAttemptAt.plusSeconds(60);
    final var secondAttemptAt = firstRetryAt;
    final var secondRetryAt = secondAttemptAt.plusSeconds(120);
    final var firstFailure = new IllegalStateException("first failure");
    final var secondFailure = new IllegalArgumentException("second failure");
    final var transaction = new TransactionTemplate(transactionManager);

    try {
      transaction.executeWithoutResult(status -> {
        sut.append("StubAggregate", aggregateId, List.of(event));
        sut.recordAttempt(event.id(), firstAttemptAt);
        sut.recordFailure(event.id(), firstRetryAt, firstFailure);
      });

      transaction.executeWithoutResult(status -> {
        sut.recordAttempt(event.id(), secondAttemptAt);
        sut.recordFailure(event.id(), secondRetryAt, secondFailure);
        softly
            .then(failureMetadata(event.id()))
            .containsExactly(
                new FailureMetadata(
                    2,
                    secondAttemptAt,
                    secondRetryAt,
                    "java.lang.IllegalArgumentException: second failure"));
        status.setRollbackOnly();
      });

      final var actual = failureMetadata(event.id());
      final var expected =
          new FailureMetadata(
              1, firstAttemptAt, firstRetryAt, "java.lang.IllegalStateException: first failure");
      softly.then(actual).containsExactly(expected);
    } finally {
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE event_id = ?", event.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  @Test
  @AssertHibernateSQLCount
  void should_truncateErrorSummary_whenExceptionMessageExceedsStorageLimit() {
    final var event = stubEvent();
    final var attemptedAt = Instant.parse("2026-12-20T12:34:56Z");
    final var prefix = IllegalStateException.class.getName() + ": ";
    final var expected = prefix + "x".repeat(1024 - prefix.length());
    final var failure = new IllegalStateException("x".repeat(2048));
    sut.append("StubAggregate", "42", List.of(event));
    sut.recordAttempt(event.id(), attemptedAt);

    sut.recordFailure(event.id(), attemptedAt.plusSeconds(60), failure);

    final var actual =
        jdbcTemplate.queryForList(
            "SELECT last_error FROM outbox_pending WHERE event_id = ?", String.class, event.id());
    then(actual).containsExactly(expected);
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  @AssertHibernateSQLCount
  void should_preserveUnicodeCharacters_whenSummaryIsTruncated(final boolean characterFits) {
    final var event = stubEvent();
    final var attemptedAt = Instant.parse("2026-12-20T12:34:56Z");
    final var prefix = IllegalStateException.class.getName() + ": ";
    final var character = Character.toString(0x1F512);
    final var messagePrefix = "x".repeat(1024 - prefix.length() - (characterFits ? 2 : 1));
    final var expected = prefix + messagePrefix + (characterFits ? character : "");
    final var failure = new IllegalStateException(messagePrefix + character + "after");
    sut.append("StubAggregate", "42", List.of(event));
    sut.recordAttempt(event.id(), attemptedAt);

    sut.recordFailure(event.id(), attemptedAt.plusSeconds(60), failure);

    final var actual =
        jdbcTemplate.queryForList(
            "SELECT last_error FROM outbox_pending WHERE event_id = ?", String.class, event.id());
    then(actual).singleElement().extracting(expected::equals).isEqualTo(true);
  }

  @Test
  @AssertHibernateSQLCount
  void should_recordExceptionType_whenMessageIsAbsent() {
    final var event = stubEvent();
    final var attemptedAt = Instant.parse("2026-12-20T12:34:56Z");
    sut.append("StubAggregate", "42", List.of(event));
    sut.recordAttempt(event.id(), attemptedAt);

    sut.recordFailure(event.id(), attemptedAt.plusSeconds(60), new IllegalStateException());

    final var actual =
        jdbcTemplate.queryForList(
            "SELECT last_error FROM outbox_pending WHERE event_id = ?", String.class, event.id());
    final var expected = IllegalStateException.class.getName();
    then(actual).containsExactly(expected);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 9, 10, 13, 127, 133, 0x2028, 0x2029})
  @AssertHibernateSQLCount
  void should_replaceControlCharacters_whenRecordingFailure(final int character) {
    final var event = stubEvent();
    final var attemptedAt = Instant.parse("2026-12-20T12:34:56Z");
    final var failure =
        new IllegalStateException("handler" + Character.toString(character) + "unavailable");
    sut.append("StubAggregate", "42", List.of(event));
    sut.recordAttempt(event.id(), attemptedAt);

    sut.recordFailure(event.id(), attemptedAt.plusSeconds(60), failure);

    final var actual =
        jdbcTemplate.queryForList(
            "SELECT last_error FROM outbox_pending WHERE event_id = ?", String.class, event.id());
    final var expected = IllegalStateException.class.getName() + ": handler unavailable";
    then(actual).containsExactly(expected);
  }

  private static EventEnvelope stubEvent() {
    return new EventEnvelope(
        UUID.randomUUID(),
        "StubEvent.Occurred",
        """
        {"value": 1}
        """);
  }

  private List<FailureMetadata> failureMetadata(final UUID eventId) {
    return jdbcTemplate.query(
        """
        SELECT attempt_count, last_attempt_at, next_attempt_at, last_error
        FROM outbox_pending WHERE event_id = ?
        """,
        (row, rowNumber) ->
            new FailureMetadata(
                row.getInt("attempt_count"),
                row.getObject("last_attempt_at", OffsetDateTime.class).toInstant(),
                row.getObject("next_attempt_at", OffsetDateTime.class).toInstant(),
                row.getString("last_error")),
        eventId);
  }

  record FailureMetadata(
      int count, Instant lastAttemptAt, Instant nextAttemptAt, String lastError) {}
}
