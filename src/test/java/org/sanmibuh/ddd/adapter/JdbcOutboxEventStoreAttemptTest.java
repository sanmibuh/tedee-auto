package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreAttemptTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;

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

    final var actual =
        jdbcTemplate.query(
            "SELECT attempt_count, last_attempt_at FROM outbox_pending WHERE event_id = ?",
            (row, rowNumber) ->
                new AttemptMetadata(
                    row.getInt("attempt_count"),
                    row.getObject("last_attempt_at", OffsetDateTime.class).toInstant()),
            event.id());
    then(actual).containsExactly(expected);
  }

  record AttemptMetadata(int count, Instant lastAttemptAt) {}
}
